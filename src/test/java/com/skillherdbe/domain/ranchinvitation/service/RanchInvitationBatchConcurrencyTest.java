package com.skillherdbe.domain.ranchinvitation.service;

import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMember;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMembership;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveRanch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillherdbe.domain.github.service.GithubRepositoryService;
import com.skillherdbe.domain.member.entity.Member;
import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.domain.ranch.entity.Ranch;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.domain.ranch.repository.RanchRepository;
import com.skillherdbe.domain.ranchinvitation.entity.RanchInvitation;
import com.skillherdbe.domain.ranchinvitation.repository.RanchInvitationRepository;
import com.skillherdbe.global.entity.UtcLocalDateTimeConverter;
import com.skillherdbe.global.security.JwtProvider;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RanchInvitationBatchConcurrencyTest {

    private static final String RANCH = "/api/v1/ranches/{ranchId}";
    private static final String INVITATIONS = RANCH + "/invitations";
    private static final long WAIT_SECONDS = 10;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtProvider jwtProvider;
    @Autowired
    private RanchRepository ranchRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private RanchInvitationRepository invitationRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private Clock clock;
    @MockitoBean
    private GithubRepositoryService githubRepositoryService;
    @Value("${spring.datasource.url}")
    private String datasourceUrl;

    private Member owner;
    private Member otherOwner;
    private Member contributor;
    private Ranch ranch;

    @BeforeEach
    void saveMembersAndRanch() {
        owner = saveMember(memberRepository, 7321L, "batch-race-owner");
        otherOwner = saveMember(memberRepository, 7322L, "batch-race-other-owner");
        contributor = saveMember(memberRepository, 7323L, "batch-race-contributor");
        ranch = saveRanch(ranchRepository, "일괄 초대 경합 Ranch", null);
        saveMembership(jdbcTemplate, ranch.getId(), owner.getId(), RanchRole.OWNER);
        saveMembership(jdbcTemplate, ranch.getId(), otherOwner.getId(), RanchRole.OWNER);
        given(githubRepositoryService.listContributorGithubIds(ranch.getGithubRepositoryId()))
                .willReturn(Set.of(contributor.getGithubId()));
    }

    @AfterEach
    void cleanFixtures() {
        jdbcTemplate.update("DELETE FROM ranch_invitations WHERE ranch_id = ?", ranch.getId());
        jdbcTemplate.update("DELETE FROM member_ranches WHERE ranch_id = ?", ranch.getId());
        ranchRepository.deleteAllByIdInBatch(List.of(ranch.getId()));
        memberRepository.deleteAllByIdInBatch(List.of(owner.getId(), otherOwner.getId(), contributor.getId()));
    }

    @Test
    @DisplayName("같은 Contributor를 동시에 일괄 초대하면 선행 배치 한 건만 새 초대를 생성한다")
    void 동일_Contributor_일괄_초대_경합_한_건만_생성() throws Exception {
        // when
        ConcurrentResponses responses = importWhileRanchLocked(importContributors(), status().isOk());

        // then
        jsonPath("$.data.counts.created").value(1).match(responses.preceding());
        status().isOk().match(responses.following());
        jsonPath("$.data.counts.created").value(0).match(responses.following());
        jsonPath("$.data.counts.alreadyInvited").value(1).match(responses.following());
        assertThat(invitationCount()).isOne();
    }

    @Test
    @DisplayName("단건 초대가 먼저 커밋되면 일괄 초대에서 이미 유효한 초대를 받은 대상으로 집계한다")
    void 단건_초대와_일괄_초대_경합_중복_제외() throws Exception {
        // given
        MockHttpServletRequestBuilder singleInvite = post(INVITATIONS, ranch.getId())
                .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\": \"MEMBER\", \"targetMemberId\": %d}".formatted(contributor.getId()));

        // when
        ConcurrentResponses responses = importWhileRanchLocked(singleInvite, status().isCreated());

        // then
        status().isOk().match(responses.following());
        jsonPath("$.data.counts.created").value(0).match(responses.following());
        jsonPath("$.data.counts.alreadyInvited").value(1).match(responses.following());
        assertThat(invitationCount()).isOne();
    }

    @Test
    @DisplayName("GitHub 응답을 기다리는 동안 초대를 수락한 Contributor는 현재 Ranch 팀원으로 집계한다")
    void GitHub_조회_중_기존_초대_수락_팀원_제외() throws Exception {
        // given
        long invitationId = invitationRepository.saveAndFlush(RanchInvitation.create(ranch, owner, contributor,
                RanchRole.MEMBER, UtcLocalDateTimeConverter.nowTruncatedToMicros(clock))).getId();
        MockHttpServletRequestBuilder accept = post("/api/v1/ranch-invitations/accept")
                .header(HttpHeaders.AUTHORIZATION, bearer(contributor))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"invitationId\": %d}".formatted(invitationId));

        // when
        MvcResult response = importWhileGithubPending(accept, status().isOk());

        // then
        status().isOk().match(response);
        jsonPath("$.data.counts.created").value(0).match(response);
        jsonPath("$.data.counts.alreadyMembers").value(1).match(response);
        assertThat(invitationRepository.findById(invitationId).orElseThrow().isAccepted()).isTrue();
        assertThat(invitationCount()).isOne();
    }

    @Test
    @DisplayName("GitHub 응답을 기다리는 동안 OWNER 권한이 강등되면 일괄 초대는 403을 반환한다")
    void GitHub_조회_중_OWNER_강등_일괄_초대_실패() throws Exception {
        // given
        MockHttpServletRequestBuilder demote = patch(RANCH + "/members/{memberId}", ranch.getId(), owner.getId())
                .header(HttpHeaders.AUTHORIZATION, bearer(otherOwner))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\": \"MEMBER\"}");

        // when
        MvcResult response = importWhileGithubPending(demote, status().isOk());

        // then
        status().isForbidden().match(response);
        jsonPath("$.code").value("FORBIDDEN").match(response);
        assertThat(invitationCount()).isZero();
    }

    @Test
    @DisplayName("GitHub 응답을 기다리는 동안 Ranch가 삭제되면 일괄 초대는 404를 반환한다")
    void GitHub_조회_중_Ranch_삭제_일괄_초대_실패() throws Exception {
        // when
        MvcResult response = importWhileGithubPending(
                delete(RANCH, ranch.getId()).header(HttpHeaders.AUTHORIZATION, bearer(otherOwner)), status().isNoContent());

        // then
        status().isNotFound().match(response);
        jsonPath("$.code").value("NOT_FOUND").match(response);
        assertThat(ranchRepository.existsById(ranch.getId())).isFalse();
        assertThat(invitationCount()).isZero();
    }

    /** 일괄 초대 요청이 같은 Ranch 행 락을 기다리는 것을 확인한 뒤 선행 초대를 커밋한다. */
    private ConcurrentResponses importWhileRanchLocked(
            MockHttpServletRequestBuilder precedingRequest, ResultMatcher precedingStatus
    ) throws Exception {
        CompletableFuture<Integer> lockHolder = new CompletableFuture<>();
        CountDownLatch allowCommit = new CountDownLatch(1);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            try {
                Future<MvcResult> preceding = executor.submit(() ->
                        performBeforeCommit(precedingRequest, precedingStatus, lockHolder, allowCommit));
                int lockingSessionId = lockHolder.get(WAIT_SECONDS, TimeUnit.SECONDS);
                Future<MvcResult> following = executor.submit(() -> mockMvc.perform(importContributors()).andReturn());
                awaitRanchLockWait(following, lockingSessionId);
                allowCommit.countDown();
                return new ConcurrentResponses(preceding.get(WAIT_SECONDS, TimeUnit.SECONDS),
                        following.get(WAIT_SECONDS, TimeUnit.SECONDS));
            } finally {
                allowCommit.countDown();
            }
        }
    }

    /** GitHub 조회를 보류한 동안 다른 Ranch 쓰기 요청이 먼저 커밋되는 것을 확인한다. */
    private MvcResult importWhileGithubPending(
            MockHttpServletRequestBuilder ranchMutation, ResultMatcher mutationStatus
    ) throws Exception {
        CompletableFuture<Boolean> githubTransactionActive = new CompletableFuture<>();
        CountDownLatch allowGithubResponse = new CountDownLatch(1);
        given(githubRepositoryService.listContributorGithubIds(ranch.getGithubRepositoryId())).willAnswer(ignored -> {
            githubTransactionActive.complete(TransactionSynchronizationManager.isActualTransactionActive());
            assertThat(allowGithubResponse.await(2 * WAIT_SECONDS, TimeUnit.SECONDS))
                    .as("GitHub Contributor 응답 허용 신호").isTrue();
            return Set.of(contributor.getGithubId());
        });

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            try {
                Future<MvcResult> batch = executor.submit(() -> mockMvc.perform(importContributors()).andReturn());
                assertThat(githubTransactionActive.get(WAIT_SECONDS, TimeUnit.SECONDS)).isFalse();
                Future<MvcResult> mutation = executor.submit(() -> mockMvc.perform(ranchMutation).andReturn());
                mutationStatus.match(mutation.get(WAIT_SECONDS, TimeUnit.SECONDS));
                allowGithubResponse.countDown();
                return batch.get(WAIT_SECONDS, TimeUnit.SECONDS);
            } finally {
                allowGithubResponse.countDown();
            }
        }
    }

    /** 선행 초대의 변경 SQL을 실행하고 커밋 직전의 잠금 세션을 알린다. */
    private MvcResult performBeforeCommit(MockHttpServletRequestBuilder request, ResultMatcher expectedStatus,
            CompletableFuture<Integer> lockHolder, CountDownLatch allowCommit) {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        try {
            return transaction.execute(ignored -> {
                try {
                    MvcResult response = mockMvc.perform(request).andExpect(expectedStatus).andReturn();
                    entityManager.flush();
                    String sessionQuery = datasourceUrl.startsWith("jdbc:postgresql:")
                            ? "SELECT pg_backend_pid()" : "SELECT SESSION_ID()";
                    lockHolder.complete(jdbcTemplate.queryForObject(sessionQuery, Integer.class));
                    assertThat(allowCommit.await(2 * WAIT_SECONDS, TimeUnit.SECONDS))
                            .as("선행 초대의 커밋 허용 신호").isTrue();
                    return response;
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError("선행 초대의 커밋 대기가 중단됐습니다.", failure);
                } catch (Exception failure) {
                    throw new AssertionError("선행 초대를 실행하지 못했습니다.", failure);
                }
            });
        } catch (RuntimeException | Error failure) {
            lockHolder.completeExceptionally(failure);
            throw failure;
        }
    }

    private void awaitRanchLockWait(Future<MvcResult> following, int lockingSessionId) throws Exception {
        String query = datasourceUrl.startsWith("jdbc:postgresql:") ? """
                SELECT COUNT(*) FROM pg_stat_activity
                WHERE datname = current_database() AND ? = ANY(pg_blocking_pids(pid))
                  AND LOWER(query) LIKE '%from ranches %'
                """ : """
                SELECT COUNT(*) FROM information_schema.sessions
                WHERE blocker_id = ? AND LOWER(executing_statement) LIKE '%from ranches %'
                """;
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
        while (System.nanoTime() < deadline) {
            if (jdbcTemplate.queryForObject(query, Long.class, lockingSessionId) > 0) {
                return;
            }
            if (following.isDone()) {
                fail("Ranch 행 락을 기다리기 전에 후행 일괄 초대가 종료됐습니다. HTTP %d",
                        following.get().getResponse().getStatus());
            }
            Thread.sleep(20);
        }
        fail("일괄 초대가 선행 요청의 Ranch 행 락을 기다리는 상태가 확인되지 않았습니다.");
    }

    private MockHttpServletRequestBuilder importContributors() {
        return post(INVITATIONS + "/import-contributors", ranch.getId())
                .header(HttpHeaders.AUTHORIZATION, bearer(owner));
    }

    private String bearer(Member member) {
        return "Bearer " + jwtProvider.createAccessToken(member.getId());
    }

    private long invitationCount() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM ranch_invitations WHERE ranch_id = ?",
                Long.class, ranch.getId());
    }

    private record ConcurrentResponses(MvcResult preceding, MvcResult following) {
    }
}

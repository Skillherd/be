package com.skillherdbe.domain.ranchinvitation.service;

import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMember;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMembership;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveRanch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillherdbe.domain.alarm.store.BrowserSseStore;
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
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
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
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RanchInvitationDecisionConcurrencyTest {

    private static final String INVITATIONS = "/api/v1/ranch-invitations";
    private static final long WAIT_SECONDS = 10;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtProvider jwtProvider;
    @Autowired
    private JsonMapper jsonMapper;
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
    private BrowserSseStore browserSseStore;
    @Value("${spring.datasource.url}")
    private String datasourceUrl;

    private Member owner;
    private Member recipient;
    private Ranch ranch;
    private long invitationId;

    @BeforeEach
    void savePendingInvitation() {
        owner = saveMember(memberRepository, 6101L, "decision-race-owner");
        recipient = saveMember(memberRepository, 6102L, "decision-race-recipient");
        ranch = saveRanch(ranchRepository, "초대 결정 경합 Ranch", null);
        saveMembership(jdbcTemplate, ranch.getId(), owner.getId(), RanchRole.OWNER);
        invitationId = saveInvitation();
    }

    @AfterEach
    void cleanFixtures() {
        jdbcTemplate.update("DELETE FROM ranch_invitations WHERE ranch_id = ?", ranch.getId());
        jdbcTemplate.update("DELETE FROM member_ranches WHERE ranch_id = ?", ranch.getId());
        ranchRepository.deleteAllByIdInBatch(List.of(ranch.getId()));
        memberRepository.deleteAllByIdInBatch(List.of(owner.getId(), recipient.getId()));
    }

    @Test
    @DisplayName("같은 초대를 동시에 수락하면 두 응답의 최초 수락 시각이 같고 멤버십은 한 건이다")
    void 동일_초대_동시_수락_최초_수락_시각_반환() throws Exception {
        // when
        ConcurrentResponses responses = runInRanchLockOrder(
                decision(Decision.ACCEPT), status().isOk(), decision(Decision.ACCEPT));

        // then
        status().isOk().match(responses.following());
        assertThat(responseTime(responses.following(), "acceptedAt"))
                .isEqualTo(responseTime(responses.preceding(), "acceptedAt"));
        assertAccepted(loadInvitation(invitationId), responses.preceding());
        verify(browserSseStore).sendToMember(eq(owner.getId()), any());
    }

    @Test
    @DisplayName("같은 초대를 동시에 거절하면 두 응답의 최초 거절 시각이 같고 멤버십은 생기지 않는다")
    void 동일_초대_동시_거절_최초_거절_시각_반환() throws Exception {
        // when
        ConcurrentResponses responses = runInRanchLockOrder(
                decision(Decision.REFUSE), status().isOk(), decision(Decision.REFUSE));

        // then
        status().isOk().match(responses.following());
        assertThat(responseTime(responses.following(), "refusedAt"))
                .isEqualTo(responseTime(responses.preceding(), "refusedAt"));
        assertRefused(loadInvitation(invitationId), responses.preceding());
        verify(browserSseStore).sendToMember(eq(owner.getId()), any());
    }

    @Test
    @DisplayName("수락이 먼저 커밋되면 같은 초대의 거절 요청이 409를 반환한다")
    void 수락_후_동시_거절_실패() throws Exception {
        // when
        ConcurrentResponses responses = runInRanchLockOrder(
                decision(Decision.ACCEPT), status().isOk(), decision(Decision.REFUSE));

        // then
        assertProcessedConflict(responses.following());
        assertAccepted(loadInvitation(invitationId), responses.preceding());
        verify(browserSseStore).sendToMember(eq(owner.getId()), any());
    }

    @Test
    @DisplayName("거절이 먼저 커밋되면 같은 초대의 수락 요청이 409를 반환한다")
    void 거절_후_동시_수락_실패() throws Exception {
        // when
        ConcurrentResponses responses = runInRanchLockOrder(
                decision(Decision.REFUSE), status().isOk(), decision(Decision.ACCEPT));

        // then
        assertProcessedConflict(responses.following());
        assertRefused(loadInvitation(invitationId), responses.preceding());
        verify(browserSseStore).sendToMember(eq(owner.getId()), any());
    }

    @Test
    @DisplayName("같은 Ranch와 회원의 서로 다른 초대는 먼저 수락한 한 건만 가입으로 이어진다")
    void 다른_초대_동시_수락_한_건만_가입() throws Exception {
        // given
        long otherInvitationId = saveInvitation();

        // when
        ConcurrentResponses responses = runInRanchLockOrder(
                decision(Decision.ACCEPT), status().isOk(), decision(Decision.ACCEPT, otherInvitationId));

        // then
        status().isConflict().match(responses.following());
        jsonPath("$.code").value("CONFLICT").match(responses.following());
        assertAccepted(loadInvitation(invitationId), responses.preceding());
        RanchInvitation otherInvitation = loadInvitation(otherInvitationId);
        assertThat(otherInvitation.isAccepted()).isFalse();
        assertThat(otherInvitation.getAcceptedAt()).isNull();
        assertThat(otherInvitation.isRefused()).isFalse();
        assertThat(otherInvitation.getRefusedAt()).isNull();
    }

    @ParameterizedTest
    @EnumSource(Decision.class)
    @DisplayName("Ranch 삭제가 먼저 커밋되면 수락과 거절 모두 404를 반환한다")
    void Ranch_삭제_후_동시_초대_처리_실패(Decision decision) throws Exception {
        // when
        ConcurrentResponses responses = runInRanchLockOrder(deleteRanch(), status().isNoContent(), decision(decision));

        // then
        status().isNotFound().match(responses.following());
        jsonPath("$.code").value("NOT_FOUND").match(responses.following());
        assertRanchDeleted();
    }

    @ParameterizedTest
    @EnumSource(Decision.class)
    @DisplayName("수락 또는 거절이 먼저 커밋되어도 뒤이은 Ranch 삭제가 관련 데이터를 정리한다")
    void 초대_처리_후_동시_Ranch_삭제_성공(Decision decision) throws Exception {
        // when
        ConcurrentResponses responses = runInRanchLockOrder(decision(decision), status().isOk(), deleteRanch());

        // then
        status().isNoContent().match(responses.following());
        assertRanchDeleted();
    }

    @ParameterizedTest
    @EnumSource(Decision.class)
    @DisplayName("읽음 처리가 먼저 커밋되면 최초 읽음 시각과 수락 또는 거절 시각이 함께 기록된다")
    void 읽음_처리_후_동시_초대_처리_성공(Decision decision) throws Exception {
        // when
        ConcurrentResponses responses = runInRanchLockOrder(watchInvitation(), status().isOk(), decision(decision));

        // then
        status().isOk().match(responses.following());
        RanchInvitation invitation = loadInvitation(invitationId);
        assertThat(invitation.isWatched()).isTrue();
        assertThat(invitation.getWatchedAt()).isEqualTo(responseTime(responses.preceding(), "watchedAt"));
        if (decision == Decision.ACCEPT) {
            assertAccepted(invitation, responses.following());
        } else {
            assertRefused(invitation, responses.following());
        }
    }

    private long saveInvitation() {
        LocalDateTime now = UtcLocalDateTimeConverter.nowTruncatedToMicros(clock);
        return invitationRepository.saveAndFlush(RanchInvitation.create(ranch, owner, recipient, RanchRole.MEMBER, now))
                .getId();
    }

    private MockHttpServletRequestBuilder decision(Decision decision) {
        return decision(decision, invitationId);
    }

    private MockHttpServletRequestBuilder decision(Decision decision, long id) {
        return request(decision.method, INVITATIONS + decision.path)
                .header(HttpHeaders.AUTHORIZATION, bearer(recipient.getId()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"invitationId\": %d}".formatted(id));
    }

    private MockHttpServletRequestBuilder deleteRanch() {
        return delete("/api/v1/ranches/{ranchId}", ranch.getId())
                .header(HttpHeaders.AUTHORIZATION, bearer(owner.getId()));
    }

    private MockHttpServletRequestBuilder watchInvitation() {
        return patch(INVITATIONS + "/{invitationId}/watch", invitationId)
                .header(HttpHeaders.AUTHORIZATION, bearer(recipient.getId()));
    }

    private String bearer(long memberId) {
        return "Bearer " + jwtProvider.createAccessToken(memberId);
    }

    private RanchInvitation loadInvitation(long id) {
        return invitationRepository.findById(id).orElseThrow();
    }

    private LocalDateTime responseTime(MvcResult response, String field) throws Exception {
        String timestamp = jsonMapper.readTree(response.getResponse().getContentAsByteArray())
                .required("data").required(field).asString();
        assertThat(timestamp).endsWith("Z");
        return OffsetDateTime.parse(timestamp).toLocalDateTime();
    }

    private void assertAccepted(RanchInvitation invitation, MvcResult acceptedResponse) throws Exception {
        assertThat(invitation.isAccepted()).isTrue();
        assertThat(invitation.getAcceptedAt()).isEqualTo(responseTime(acceptedResponse, "acceptedAt"));
        assertThat(invitation.isRefused()).isFalse();
        assertThat(invitation.getRefusedAt()).isNull();
        assertThat(recipientMembershipCount()).isOne();
    }

    private void assertRefused(RanchInvitation invitation, MvcResult refusedResponse) throws Exception {
        assertThat(invitation.isRefused()).isTrue();
        assertThat(invitation.getRefusedAt()).isEqualTo(responseTime(refusedResponse, "refusedAt"));
        assertThat(invitation.isAccepted()).isFalse();
        assertThat(invitation.getAcceptedAt()).isNull();
        assertThat(recipientMembershipCount()).isZero();
    }

    private void assertProcessedConflict(MvcResult response) throws Exception {
        status().isConflict().match(response);
        jsonPath("$.code").value("CONFLICT").match(response);
        jsonPath("$.message").value("이미 처리된 초대입니다.").match(response);
    }

    private long recipientMembershipCount() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM member_ranches WHERE ranch_id = ? AND member_id = ?",
                Long.class, ranch.getId(), recipient.getId());
    }

    private void assertRanchDeleted() {
        assertThat(ranchRepository.existsById(ranch.getId())).isFalse();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM ranch_invitations WHERE ranch_id = ?",
                Long.class, ranch.getId())).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM member_ranches WHERE ranch_id = ?",
                Long.class, ranch.getId())).isZero();
    }

    /** 후행 요청이 실제로 같은 Ranch 행 락에서 대기하는 것을 확인한 뒤 선행 커밋을 허용한다. */
    private ConcurrentResponses runInRanchLockOrder(
            MockHttpServletRequestBuilder precedingRequest, ResultMatcher precedingStatus,
            MockHttpServletRequestBuilder followingRequest
    ) throws Exception {
        CompletableFuture<Integer> lockHolder = new CompletableFuture<>();
        CountDownLatch allowCommit = new CountDownLatch(1);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            try {
                Future<MvcResult> preceding = executor.submit(() ->
                        performBeforeCommit(precedingRequest, precedingStatus, lockHolder, allowCommit));
                int lockingSessionId = lockHolder.get(WAIT_SECONDS, TimeUnit.SECONDS);
                Future<MvcResult> following = executor.submit(() -> mockMvc.perform(followingRequest).andReturn());
                awaitRanchLockWait(following, lockingSessionId);
                allowCommit.countDown();
                return new ConcurrentResponses(preceding.get(WAIT_SECONDS, TimeUnit.SECONDS),
                        following.get(WAIT_SECONDS, TimeUnit.SECONDS));
            } finally {
                allowCommit.countDown();
            }
        }
    }

    /** 변경 SQL을 실행하고 같은 트랜잭션의 DB 세션을 알린 뒤 커밋 신호를 기다린다. */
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
                            .as("선행 요청의 커밋 신호").isTrue();
                    return response;
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError("선행 트랜잭션의 커밋 대기가 중단됐습니다.", failure);
                } catch (Exception failure) {
                    throw new AssertionError("선행 요청을 실행하지 못했습니다.", failure);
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
                fail("Ranch 행 락을 기다리기 전에 후행 요청이 종료됐습니다. HTTP %d",
                        following.get().getResponse().getStatus());
            }
            Thread.sleep(20);
        }
        fail("후행 요청이 선행 요청의 Ranch 행 락을 기다리는 상태가 확인되지 않았습니다.");
    }

    private record ConcurrentResponses(MvcResult preceding, MvcResult following) {
    }

    private enum Decision {
        ACCEPT(HttpMethod.POST, "/accept"), REFUSE(HttpMethod.PATCH, "/refuse");

        private final HttpMethod method;
        private final String path;

        Decision(HttpMethod method, String path) {
            this.method = method;
            this.path = path;
        }
    }
}

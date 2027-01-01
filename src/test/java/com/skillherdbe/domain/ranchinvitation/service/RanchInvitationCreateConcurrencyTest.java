package com.skillherdbe.domain.ranchinvitation.service;

import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMember;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMembership;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveRanch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.fail;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.domain.ranch.repository.MemberRanchRepository;
import com.skillherdbe.domain.ranch.repository.RanchRepository;
import com.skillherdbe.global.security.JwtProvider;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RanchInvitationCreateConcurrencyTest {

    private static final String RANCH = "/api/v1/ranches/{ranchId}";
    private static final String MEMBERSHIP = RANCH + "/members/{memberId}";
    private static final long WAIT_SECONDS = 10;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtProvider jwtProvider;
    @Autowired
    private RanchRepository ranchRepository;
    @Autowired
    private MemberRanchRepository memberRanchRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Value("${spring.datasource.url}")
    private String datasourceUrl;

    private final List<Long> memberIds = new ArrayList<>();
    private long ranchId;
    private long firstOwnerId;
    private long secondOwnerId;
    private long targetId;

    @BeforeEach
    void saveRanchAndMembers() {
        firstOwnerId = createMember(5401L, "invitation-first-owner");
        secondOwnerId = createMember(5402L, "invitation-second-owner");
        targetId = createMember(5403L, "invitation-target");
        ranchId = saveRanch(ranchRepository, "초대가 경합하는 Ranch", null).getId();
        saveMembership(jdbcTemplate, ranchId, firstOwnerId, RanchRole.OWNER);
        saveMembership(jdbcTemplate, ranchId, secondOwnerId, RanchRole.OWNER);
    }

    @AfterEach
    void cleanFixtures() {
        jdbcTemplate.update("DELETE FROM ranch_invitations WHERE ranch_id = ?", ranchId);
        jdbcTemplate.update("DELETE FROM member_ranches WHERE ranch_id = ?", ranchId);
        ranchRepository.deleteAllByIdInBatch(List.of(ranchId));
        memberRepository.deleteAllByIdInBatch(memberIds);
    }

    @Test
    @DisplayName("두 OWNER가 같은 회원을 동시에 초대하면 선행 요청 한 건만 성공한다")
    void 동일_대상_동시_초대_한_건만_생성() throws Exception {
        // when / then
        inviteWhileRanchIsLocked(invite(firstOwnerId, targetId), status().isCreated(),
                secondOwnerId, status().isConflict(), "CONFLICT");
        assertThat(invitationTargetIds()).containsExactly(targetId);
    }

    @Test
    @DisplayName("Ranch 삭제가 먼저 커밋되면 대기하던 초대가 404를 반환한다")
    void Ranch_삭제와_동시_초대_실패() throws Exception {
        // given
        long existingRecipientId = createMember(5404L, "invitation-existing-recipient");
        mockMvc.perform(invite(secondOwnerId, existingRecipientId)).andExpect(status().isCreated());

        // when / then
        inviteWhileRanchIsLocked(delete(RANCH, ranchId).header(HttpHeaders.AUTHORIZATION, bearer(secondOwnerId)),
                status().isNoContent(), firstOwnerId, status().isNotFound(), "NOT_FOUND");
        assertThat(ranchRepository.existsById(ranchId)).isFalse();
        assertThat(invitationTargetIds()).isEmpty();
    }

    @Test
    @DisplayName("다른 OWNER를 남기고 스스로 제외된 OWNER의 대기 중인 초대가 404를 반환한다")
    void OWNER_자기_제외와_동시_초대_실패() throws Exception {
        // when / then
        inviteWhileRanchIsLocked(removeMember(firstOwnerId, firstOwnerId),
                status().isNoContent(), firstOwnerId, status().isNotFound(), "NOT_FOUND");
        assertThat(memberRanchRepository.findRoleByRanchIdAndMemberId(ranchId, firstOwnerId)).isEmpty();
        assertThat(memberRanchRepository.findRoleByRanchIdAndMemberId(ranchId, secondOwnerId))
                .contains(RanchRole.OWNER);
        assertThat(invitationTargetIds()).isEmpty();
    }

    @Test
    @DisplayName("기존 MEMBER 제외가 먼저 커밋되면 같은 회원을 대상으로 대기하던 초대가 성공한다")
    void 대상_MEMBER_제외와_동시_재초대_성공() throws Exception {
        // given
        saveMembership(jdbcTemplate, ranchId, targetId, RanchRole.MEMBER);

        // when / then
        inviteWhileRanchIsLocked(removeMember(secondOwnerId, targetId),
                status().isNoContent(), firstOwnerId, status().isCreated(), "201");
        assertThat(memberRepository.existsById(targetId)).isTrue();
        assertThat(memberRanchRepository.findRoleByRanchIdAndMemberId(ranchId, targetId)).isEmpty();
        assertThat(invitationTargetIds()).containsExactly(targetId);
    }

    @Test
    @DisplayName("OWNER 강등이 먼저 커밋되면 대기하던 초대는 갱신된 역할을 확인하고 403을 반환한다")
    void OWNER_강등과_동시_초대_실패() throws Exception {
        // given
        MockHttpServletRequestBuilder demotion = patch(MEMBERSHIP, ranchId, firstOwnerId)
                .header(HttpHeaders.AUTHORIZATION, bearer(secondOwnerId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"MEMBER\"}");

        // when / then
        inviteWhileRanchIsLocked(demotion, status().isOk(), firstOwnerId, status().isForbidden(), "FORBIDDEN");
        assertThat(memberRanchRepository.findRoleByRanchIdAndMemberId(ranchId, firstOwnerId))
                .contains(RanchRole.MEMBER);
        assertThat(memberRanchRepository.findRoleByRanchIdAndMemberId(ranchId, secondOwnerId))
                .contains(RanchRole.OWNER);
        assertThat(invitationTargetIds()).isEmpty();
    }

    /**
     * 선행 API가 Ranch 행 락을 보유한 동안 별도 스레드에서 같은 Ranch에 초대를 보낸다.
     * 후행 초대가 DB에서 실제로 락을 기다리는지 확인하고, 선행 요청의 커밋 이후 초대 응답을 검증한다.
     * @param precedingRequest Ranch 행 락을 먼저 획득할 API 요청
     * @param precedingStatus 선행 요청의 기대 HTTP 상태
     * @param inviteRequesterId 후행 초대를 보내는 회원 ID
     * @param invitationStatus 후행 초대의 기대 HTTP 상태
     * @param invitationCode 후행 초대의 응답 본문에 포함될 코드
     */
    private void inviteWhileRanchIsLocked(
            MockHttpServletRequestBuilder precedingRequest, ResultMatcher precedingStatus,
            long inviteRequesterId, ResultMatcher invitationStatus, String invitationCode
    ) throws Exception {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        CompletableFuture<Integer> lockHolder = new CompletableFuture<>();
        CountDownLatch releaseLock = new CountDownLatch(1);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            try {
                Future<?> preceding = executor.submit(() -> {
                    try {
                        transaction.executeWithoutResult(ignored -> {
                            assertThatCode(() -> mockMvc.perform(precedingRequest).andExpect(precedingStatus))
                                    .doesNotThrowAnyException();
                            // 변경 SQL을 실행한 뒤 락 보유 세션을 알리고, 래치가 열릴 때까지 커밋을 보류한다.
                            entityManager.flush();
                            lockHolder.complete(currentSessionId());
                            assertThatCode(() -> assertThat(releaseLock.await(2 * WAIT_SECONDS, TimeUnit.SECONDS))
                                    .as("선행 요청의 커밋 신호").isTrue()).doesNotThrowAnyException();
                        });
                    } catch (RuntimeException | Error failure) {
                        lockHolder.completeExceptionally(failure);
                        throw failure;
                    }
                });
                int lockingSessionId = lockHolder.get(WAIT_SECONDS, TimeUnit.SECONDS);

                Future<MvcResult> invitation = executor.submit(() ->
                        mockMvc.perform(invite(inviteRequesterId, targetId)).andReturn());
                awaitRanchLockWait(invitation, lockingSessionId);

                releaseLock.countDown();
                preceding.get(WAIT_SECONDS, TimeUnit.SECONDS);
                MvcResult response = invitation.get(WAIT_SECONDS, TimeUnit.SECONDS);
                invitationStatus.match(response);
                jsonPath("$.code").value(invitationCode).match(response);
            } finally {
                // 검증에 실패해도 대기 중인 선행 스레드가 커밋 신호를 받을 수 있게 한다.
                releaseLock.countDown();
            }
        }
    }

    private int currentSessionId() {
        String query = datasourceUrl.startsWith("jdbc:postgresql:") ? "SELECT pg_backend_pid()" : "SELECT SESSION_ID()";
        return jdbcTemplate.queryForObject(query, Integer.class);
    }

    private void awaitRanchLockWait(Future<MvcResult> invitation, int lockingSessionId) throws Exception {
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
            if (invitation.isDone()) {
                fail("Ranch 행 락을 기다리기 전에 초대 요청이 종료됐습니다. HTTP %d",
                        invitation.get().getResponse().getStatus());
            }
            Thread.sleep(20);
        }
        fail("선행 트랜잭션이 보유한 Ranch 행 락을 초대 요청이 기다리는 상태가 확인되지 않았습니다.");
    }

    private List<Long> invitationTargetIds() {
        return jdbcTemplate.queryForList("SELECT target_member_id FROM ranch_invitations WHERE ranch_id = ?",
                Long.class, ranchId);
    }

    private long createMember(long githubId, String login) {
        long id = saveMember(memberRepository, githubId, login).getId();
        memberIds.add(id);
        return id;
    }

    private MockHttpServletRequestBuilder invite(long requesterId, long targetMemberId) {
        return post(RANCH + "/invitations", ranchId)
                .header(HttpHeaders.AUTHORIZATION, bearer(requesterId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"MEMBER\",\"targetMemberId\":%d}".formatted(targetMemberId));
    }

    private MockHttpServletRequestBuilder removeMember(long requesterId, long removedMemberId) {
        return delete(MEMBERSHIP, ranchId, removedMemberId).header(HttpHeaders.AUTHORIZATION, bearer(requesterId));
    }

    private String bearer(long memberId) {
        return "Bearer " + jwtProvider.createAccessToken(memberId);
    }
}

package com.skillherdbe.domain.ranchinvitation.service;

import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMember;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMembership;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveRanch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.fail;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RanchInvitationWatchConcurrencyTest {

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
    @Value("${spring.datasource.url}")
    private String datasourceUrl;

    private long ownerId;
    private long recipientId;
    private long ranchId;
    private long invitationId;

    @BeforeEach
    void saveUnreadInvitation() {
        Member owner = saveMember(memberRepository, 5901L, "watch-race-owner");
        ownerId = owner.getId();
        Member recipient = saveMember(memberRepository, 5902L, "watch-race-recipient");
        recipientId = recipient.getId();
        Ranch ranch = saveRanch(ranchRepository, "읽지 않은 초대가 있는 Ranch", null);
        ranchId = ranch.getId();
        saveMembership(jdbcTemplate, ranchId, ownerId, RanchRole.OWNER);
        invitationId = invitationRepository.saveAndFlush(RanchInvitation.create(
                ranch, owner, recipient, RanchRole.MEMBER, UtcLocalDateTimeConverter.nowTruncatedToMicros(clock))).getId();
    }

    @AfterEach
    void cleanFixtures() {
        jdbcTemplate.update("DELETE FROM ranch_invitations WHERE ranch_id = ?", ranchId);
        jdbcTemplate.update("DELETE FROM member_ranches WHERE ranch_id = ?", ranchId);
        ranchRepository.deleteAllByIdInBatch(List.of(ranchId));
        memberRepository.deleteAllByIdInBatch(List.of(ownerId, recipientId));
    }

    @Test
    @DisplayName("Ranch 삭제가 먼저 커밋되면 락을 기다리던 초대 읽음 요청이 404를 반환한다")
    void Ranch_삭제와_동시_읽음_처리_실패() throws Exception {
        // given
        CompletableFuture<Integer> lockHolder = new CompletableFuture<>();
        CountDownLatch commitDeletion = new CountDownLatch(1);

        // when
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            try {
                Future<?> deletion = executor.submit(() -> deleteWhileHoldingRanchLock(lockHolder, commitDeletion));
                int deletingSessionId = lockHolder.get(WAIT_SECONDS, TimeUnit.SECONDS);

                Future<MvcResult> watch = executor.submit(() -> mockMvc.perform(
                        patch("/api/v1/ranch-invitations/{invitationId}/watch", invitationId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(recipientId)))
                        .andReturn());
                awaitRanchLockWait(watch, deletingSessionId);
                commitDeletion.countDown();

                // then
                deletion.get(WAIT_SECONDS, TimeUnit.SECONDS);
                MvcResult response = watch.get(WAIT_SECONDS, TimeUnit.SECONDS);
                status().isNotFound().match(response);
                jsonPath("$.code").value("NOT_FOUND").match(response);
            } finally {
                commitDeletion.countDown();
            }
        }
        assertThat(ranchRepository.existsById(ranchId)).isFalse();
        assertThat(invitationRepository.existsById(invitationId)).isFalse();
    }

    /** 삭제 SQL 실행 후 Ranch 행 락을 보유한 세션을 알리고 커밋 신호를 기다린다. */
    private void deleteWhileHoldingRanchLock(CompletableFuture<Integer> lockHolder, CountDownLatch commitDeletion) {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);

        try {
            transaction.executeWithoutResult(ignored -> {
                assertThatCode(() -> mockMvc.perform(delete("/api/v1/ranches/{ranchId}", ranchId)
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(ownerId)))
                        .andExpect(status().isNoContent())).doesNotThrowAnyException();
                entityManager.flush();
                String sessionQuery = datasourceUrl.startsWith("jdbc:postgresql:")
                        ? "SELECT pg_backend_pid()" : "SELECT SESSION_ID()";
                lockHolder.complete(jdbcTemplate.queryForObject(sessionQuery, Integer.class));
                assertThatCode(() -> assertThat(commitDeletion.await(2 * WAIT_SECONDS, TimeUnit.SECONDS))
                        .as("삭제 트랜잭션의 커밋 신호").isTrue()).doesNotThrowAnyException();
            });
        } catch (RuntimeException | Error failure) {
            lockHolder.completeExceptionally(failure);
            throw failure;
        }
    }

    /** 읽음 요청의 Ranch 조회가 삭제 세션의 락을 실제로 기다리는지 확인한다. */
    private void awaitRanchLockWait(Future<MvcResult> watch, int deletingSessionId) throws Exception {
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
            if (jdbcTemplate.queryForObject(query, Long.class, deletingSessionId) > 0) {
                return;
            }
            if (watch.isDone()) {
                fail("Ranch 행 락을 기다리기 전에 읽음 요청이 종료됐습니다. HTTP %d",
                        watch.get().getResponse().getStatus());
            }
            Thread.sleep(20);
        }
        fail("읽음 요청이 삭제 세션의 Ranch 행 락을 기다리는 상태가 확인되지 않았습니다.");
    }
}

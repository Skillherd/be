package com.skillherdbe.domain.ranch.service;

import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMember;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMembership;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveRanch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.domain.ranch.dto.RanchUpdateReqDto;
import com.skillherdbe.domain.ranch.dto.RanchUpdateResDto;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.domain.ranch.repository.RanchRepository;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RanchWriteConcurrencyTest {

    @Autowired
    private RanchWriteService ranchWriteService;

    @Autowired
    private RanchRepository ranchRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private long ranchId;
    private long firstOwnerId;
    private long secondOwnerId;

    @BeforeEach
    void saveRanchWithTwoOwners() {
        firstOwnerId = saveMember(memberRepository, 3401L, "first-ranch-owner").getId();
        secondOwnerId = saveMember(memberRepository, 3402L, "second-ranch-owner").getId();
        ranchId = saveRanch(ranchRepository, "수정 전 Ranch", null).getId();
        saveMembership(jdbcTemplate, ranchId, firstOwnerId, RanchRole.OWNER);
        saveMembership(jdbcTemplate, ranchId, secondOwnerId, RanchRole.OWNER);
    }

    @AfterEach
    void cleanFixtures() {
        jdbcTemplate.update("DELETE FROM member_ranches WHERE ranch_id = ?", ranchId);
        ranchRepository.deleteById(ranchId);
        memberRepository.deleteAllByIdInBatch(List.of(firstOwnerId, secondOwnerId));
    }

    @Test
    @DisplayName("두 OWNER가 같은 Ranch를 수정하면 첫 번째 쓰기 락이 풀린 후 다음 수정이 반영된다")
    void Ranch_이름_수정_동시_요청_순차_처리_성공() throws Exception {
        // given
        CountDownLatch firstLockAcquired = new CountDownLatch(1);
        CountDownLatch releaseFirstUpdate = new CountDownLatch(1);
        CountDownLatch secondUpdateStarted = new CountDownLatch(1);
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            try {
                // when
                Future<RanchUpdateResDto> firstUpdate = executor.submit(() -> transaction.execute(status -> {
                    ranchRepository.findByIdForUpdate(ranchId).orElseThrow();
                    firstLockAcquired.countDown();
                    awaitUpdateSignal(releaseFirstUpdate);
                    return ranchWriteService.updateRanch(firstOwnerId, ranchId, new RanchUpdateReqDto("첫 이름"));
                }));
                assertThat(firstLockAcquired.await(5, TimeUnit.SECONDS)).isTrue();
                Future<RanchUpdateResDto> secondUpdate = executor.submit(() -> {
                    secondUpdateStarted.countDown();
                    return ranchWriteService.updateRanch(secondOwnerId, ranchId, new RanchUpdateReqDto("두 번째 이름"));
                });
                assertThat(secondUpdateStarted.await(5, TimeUnit.SECONDS)).isTrue();

                // then
                assertThatThrownBy(() -> secondUpdate.get(200, TimeUnit.MILLISECONDS))
                        .isInstanceOf(TimeoutException.class);
                releaseFirstUpdate.countDown();
                assertThat(firstUpdate.get(5, TimeUnit.SECONDS).name()).isEqualTo("첫 이름");
                assertThat(secondUpdate.get(5, TimeUnit.SECONDS).name()).isEqualTo("두 번째 이름");
            } finally {
                releaseFirstUpdate.countDown();
            }
        }
        assertThat(ranchRepository.findById(ranchId).orElseThrow().getName()).isEqualTo("두 번째 이름");
    }

    private static void awaitUpdateSignal(CountDownLatch releaseFirstUpdate) {
        try {
            if (!releaseFirstUpdate.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError("첫 수정 트랜잭션을 진행할 수 없습니다.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError("첫 수정 트랜잭션의 대기가 중단됐습니다.", exception);
        }
    }
}

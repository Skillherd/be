package com.skillherdbe.domain.ranch.service;

import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMember;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMembership;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveRanch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.domain.ranch.dto.RanchMemberRoleUpdateReqDto;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.domain.ranch.repository.MemberRanchRepository;
import com.skillherdbe.domain.ranch.repository.RanchRepository;
import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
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
class RanchMemberConcurrencyTest {

    @Autowired
    private RanchWriteService ranchWriteService;

    @Autowired
    private RanchRepository ranchRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private MemberRanchRepository memberRanchRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private long ranchId;
    private long firstOwnerId;
    private long secondOwnerId;

    @BeforeEach
    void saveRanchWithTwoOwners() {
        firstOwnerId = saveMember(memberRepository, 4301L, "first-team-owner").getId();
        secondOwnerId = saveMember(memberRepository, 4302L, "second-team-owner").getId();
        ranchId = saveRanch(ranchRepository, "두 OWNER의 Ranch", null).getId();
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
    @DisplayName("OWNER 제외와 강등이 경합하면 나중 요청은 커밋된 OWNER 수를 다시 확인한다")
    void Ranch_팀원_제외와_강등_경합_마지막_OWNER_유지() throws Exception {
        CountDownLatch firstRemovalPending = new CountDownLatch(1);
        CountDownLatch releaseFirstRemoval = new CountDownLatch(1);
        CountDownLatch secondUpdateStarted = new CountDownLatch(1);
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            try {
                Future<?> firstRemoval = executor.submit(() -> transaction.executeWithoutResult(status -> {
                    ranchWriteService.removeRanchMember(firstOwnerId, ranchId, firstOwnerId);
                    memberRanchRepository.flush();
                    firstRemovalPending.countDown();
                    awaitCommitSignal(releaseFirstRemoval);
                }));
                assertThat(firstRemovalPending.await(5, TimeUnit.SECONDS)).isTrue();

                Future<?> secondUpdate = executor.submit(() -> {
                    secondUpdateStarted.countDown();
                    ranchWriteService.updateRanchMemberRole(
                            secondOwnerId, ranchId, secondOwnerId, new RanchMemberRoleUpdateReqDto(RanchRole.MEMBER));
                });
                assertThat(secondUpdateStarted.await(5, TimeUnit.SECONDS)).isTrue();
                assertThatThrownBy(() -> secondUpdate.get(200, TimeUnit.MILLISECONDS))
                        .isInstanceOf(TimeoutException.class);

                releaseFirstRemoval.countDown();
                firstRemoval.get(5, TimeUnit.SECONDS);
                ExecutionException failedUpdate = assertThrows(ExecutionException.class,
                        () -> secondUpdate.get(5, TimeUnit.SECONDS));
                CustomException conflict = assertInstanceOf(CustomException.class, failedUpdate.getCause());
                assertThat(conflict.getErrorCode()).isEqualTo(CommonErrorCode.CONFLICT);
            } finally {
                releaseFirstRemoval.countDown();
            }
        }

        assertThat(memberRanchRepository.findByRanchIdAndMemberId(ranchId, firstOwnerId)).isEmpty();
        assertThat(memberRanchRepository.findRoleByRanchIdAndMemberId(ranchId, secondOwnerId)).contains(RanchRole.OWNER);
        assertThat(memberRanchRepository.countByRanchIdAndRole(ranchId, RanchRole.OWNER)).isEqualTo(1);
    }

    private static void awaitCommitSignal(CountDownLatch releaseFirstRemoval) {
        try {
            if (!releaseFirstRemoval.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError("첫 제외 트랜잭션을 커밋할 수 없습니다.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError("첫 제외 트랜잭션의 대기가 중단됐습니다.", exception);
        }
    }
}

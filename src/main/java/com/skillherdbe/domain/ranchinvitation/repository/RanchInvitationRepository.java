package com.skillherdbe.domain.ranchinvitation.repository;

import com.skillherdbe.domain.ranchinvitation.entity.RanchInvitation;
import java.time.LocalDateTime;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RanchInvitationRepository extends JpaRepository<RanchInvitation, Long> {

    /**
     * 대상 회원이 아직 수락하지 않았고 기준 시각 이후에 만료되는 초대가 있는지 조회한다.
     * @param ranchId 대상 Ranch ID
     * @param targetMemberId 초대 대상 회원 ID
     * @param now 만료 여부를 판단할 기준 시각
     * @return 수락 가능한 초대가 있으면 true
     */
    boolean existsByRanch_IdAndTargetMember_IdAndAcceptedFalseAndExpiresAtAfter(
            long ranchId, long targetMemberId, LocalDateTime now
    );

    /**
     * Ranch에 속한 초대를 삭제한다.
     * @param ranchId 삭제할 Ranch ID
     */
    @Modifying
    @Query("DELETE FROM RanchInvitation invitation WHERE invitation.ranch.id = :ranchId")
    void deleteAllByRanchId(@Param("ranchId") long ranchId);
}

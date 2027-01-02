package com.skillherdbe.domain.ranchinvitation.repository;

import com.skillherdbe.domain.ranchinvitation.entity.RanchInvitation;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RanchInvitationRepository extends JpaRepository<RanchInvitation, Long> {

    /**
     * Ranch 행 락 획득과 초대 대상 확인에 필요한 ID를 조회한다.
     * @param invitationId 대상 초대 ID
     * @return Ranch ID와 초대 대상 회원 ID
     */
    @Query("""
            SELECT new com.skillherdbe.domain.ranchinvitation.repository.RanchInvitationAccessRow(
                invitation.ranch.id, invitation.targetMember.id
            )
            FROM RanchInvitation invitation
            WHERE invitation.id = :invitationId
            """)
    Optional<RanchInvitationAccessRow> findAccessByInvitationId(@Param("invitationId") long invitationId);

    /**
     * 수락·거절 결과를 알릴 발신자와 초대 대상자의 표시 정보를 조회한다.
     * @param invitationId 상태가 확정된 초대 ID
     * @return 발신자, Ranch 및 초대 대상자의 표시 정보
     */
    @Query("""
            SELECT new com.skillherdbe.domain.ranchinvitation.repository.RanchInvitationDecisionRecipientRow(
                invitation.invitedBy.id, invitation.ranch.id, recipient.name, recipient.githubLogin
            )
            FROM RanchInvitation invitation
            JOIN invitation.targetMember recipient
            WHERE invitation.id = :invitationId
            """)
    Optional<RanchInvitationDecisionRecipientRow> findDecisionRecipient(@Param("invitationId") long invitationId);

    /**
     * 대상 회원의 미수락·미거절 초대 중 기준 시각 이후에 만료되는 초대가 있는지 조회한다.
     * @param ranchId 대상 Ranch ID
     * @param targetMemberId 초대 대상 회원 ID
     * @param now 만료 여부를 판단할 기준 시각
     * @return 수락 가능한 초대가 있으면 true
     */
    boolean existsByRanch_IdAndTargetMember_IdAndAcceptedFalseAndRefusedFalseAndExpiresAtAfter(
            long ranchId, long targetMemberId, LocalDateTime now
    );

    /**
     * 수락 가능한 초대를 이미 받은 대상 회원 ID를 한 번에 조회한다.
     * @param ranchId 대상 Ranch ID
     * @param memberIds 대상 Skillherd 회원 ID
     * @param now 만료 여부를 판단할 기준 시각
     * @return 아직 유효한 미수락·미거절 초대를 받은 대상 회원 ID
     */
    @Query("""
            SELECT DISTINCT invitation.targetMember.id FROM RanchInvitation invitation
            WHERE invitation.ranch.id = :ranchId AND invitation.targetMember.id IN :memberIds
                AND invitation.accepted = false AND invitation.refused = false AND invitation.expiresAt > :now
            """)
    Set<Long> findPendingTargetMemberIds(@Param("ranchId") long ranchId,
            @Param("memberIds") Collection<Long> memberIds, @Param("now") LocalDateTime now);

    /**
     * Ranch에 속한 초대를 삭제한다.
     * @param ranchId 삭제할 Ranch ID
     */
    @Modifying
    @Query("DELETE FROM RanchInvitation invitation WHERE invitation.ranch.id = :ranchId")
    void deleteAllByRanchId(@Param("ranchId") long ranchId);
}

package com.skillherdbe.domain.ranchinvitation.repository;

import com.skillherdbe.domain.ranchinvitation.entity.RanchInvitation;
import java.time.LocalDateTime;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface RanchReceivedInvitationReadRepository extends Repository<RanchInvitation, Long> {

    String RECEIVED_INVITATION_FILTER = """
            WHERE invitation.targetMember.id = :targetMemberId
                AND invitation.accepted = false
                AND invitation.expiresAt > :now
                AND NOT (invitation.watched = true AND invitation.refused = true)
                AND NOT EXISTS (
                    SELECT 1 FROM MemberRanch membership
                    WHERE membership.ranch.id = ranch.id AND membership.member.id = :targetMemberId
                )
            """;

    /**
     * 대상 회원의 미수락 초대 중 유효기간 내에 있고 읽음과 거절을 모두 마치지 않은 항목을 조회한다.
     * @param targetMemberId 인증된 초대 대상 회원 ID
     * @param now 만료를 판정할 UTC 기준 시각
     * @param pageable 조회할 페이지 번호와 크기
     * @return 현재 참여 중인 Ranch를 제외한 받은 초대와 다음 페이지 유무
     */
    @Query("""
            SELECT new com.skillherdbe.domain.ranchinvitation.repository.RanchReceivedInvitationRow(
                invitation.id, ranch.id, ranch.name, ranch.description, inviter.id, inviter.githubLogin, inviter.name,
                invitation.role, invitation.createdAt, invitation.expiresAt, invitation.watched, invitation.watchedAt,
                invitation.refused, invitation.refusedAt
            )
            FROM RanchInvitation invitation
            JOIN invitation.ranch ranch
            JOIN invitation.invitedBy inviter
            """ + RECEIVED_INVITATION_FILTER + """
            ORDER BY invitation.createdAt DESC, invitation.id DESC
            """)
    Slice<RanchReceivedInvitationRow> findReceivedInvitations(
            @Param("targetMemberId") long targetMemberId,
            @Param("now") LocalDateTime now,
            Pageable pageable
    );

    /**
     * 받은 초대 목록에 나타나는 항목 중 읽음 처리되지 않은 전체 건수를 집계한다.
     * @param targetMemberId 인증된 초대 대상 회원 ID
     * @param now 만료를 판정할 UTC 기준 시각
     * @return 안 읽은 초대의 전체 개수
     */
    @Query("""
            SELECT COUNT(invitation.id)
            FROM RanchInvitation invitation
            JOIN invitation.ranch ranch
            """ + RECEIVED_INVITATION_FILTER + """
                AND invitation.watched = false
            """)
    long countUnreadInvitations(@Param("targetMemberId") long targetMemberId, @Param("now") LocalDateTime now);
}

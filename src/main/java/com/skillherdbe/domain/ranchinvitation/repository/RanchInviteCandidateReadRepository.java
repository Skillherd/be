package com.skillherdbe.domain.ranchinvitation.repository;

import com.skillherdbe.domain.ranch.entity.MemberRanch;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface RanchInviteCandidateReadRepository extends Repository<MemberRanch, Long> {

    /**
     * 요청자의 Ranch 역할과 아직 참여하지 않은 회원 중 사용자명이 일치하는 후보를 조회한다.
     * @param requesterId 인증된 Skillherd 회원 ID
     * @param ranchId 초대 대상 Ranch ID
     * @param ownerRole 후보 조회에 필요한 Ranch 역할
     * @param keyword 소문자로 정규화한 GitHub 사용자명 검색어
     * @return 역할과 후보를 담은 행 목록. 후보가 없으면 요청자의 역할만 담은 행을 반환한다.
     */
    @Query("""
            SELECT new com.skillherdbe.domain.ranchinvitation.repository.RanchInviteCandidateRow(
                requester.role, candidate.id, candidate.githubLogin, candidate.name, candidate.avatarUrl,
                candidate.email
            )
            FROM MemberRanch requester
            LEFT JOIN Member candidate ON requester.role = :ownerRole
                AND LOCATE(:keyword, LOWER(candidate.githubLogin)) > 0
                AND NOT EXISTS (
                    SELECT 1 FROM MemberRanch membership
                    WHERE membership.ranch.id = :ranchId AND membership.member.id = candidate.id
                )
            WHERE requester.ranch.id = :ranchId AND requester.member.id = :requesterId
            ORDER BY LOWER(candidate.githubLogin) ASC, candidate.id ASC
            """)
    List<RanchInviteCandidateRow> findCandidates(
            @Param("requesterId") long requesterId,
            @Param("ranchId") long ranchId,
            @Param("ownerRole") RanchRole ownerRole,
            @Param("keyword") String keyword
    );
}

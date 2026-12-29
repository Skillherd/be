package com.skillherdbe.domain.ranch.repository;

import com.skillherdbe.domain.ranch.entity.MemberRanch;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface MemberRanchReadRepository extends Repository<MemberRanch, Long> {

    /**
     * 한 SQL에서 회원이 참여 중인 Ranch의 전체 건수와 요청한 구간을 읽는다.
     * @param memberId 인증된 Skillherd 회원 ID
     * @param offset 건너뛸 항목 수
     * @param lastRowNumber 조회 구간에 포함할 마지막 행 번호
     * @return Ranch와 전체 건수, 빈 구간인 경우 전체 건수만 담은 행
     */
    @Query("""
            SELECT new com.skillherdbe.domain.ranch.repository.RanchListRow(
                pageRows.ranchId, pageRows.name, pageRows.description, pageRows.githubRepositoryName,
                pageRows.githubRepositoryUrl, pageRows.myRole, pageRows.updatedAt, totals.totalCount
            )
            FROM (
                SELECT COUNT(membership.id) AS totalCount
                FROM MemberRanch membership
                WHERE membership.member.id = :memberId
            ) totals
            LEFT JOIN (
                SELECT ranch.id AS ranchId, ranch.name AS name, ranch.description AS description,
                       ranch.githubRepositoryName AS githubRepositoryName,
                       ranch.githubRepositoryUrl AS githubRepositoryUrl,
                       membership.role AS myRole, ranch.updatedAt AS updatedAt,
                       ROW_NUMBER() OVER (ORDER BY ranch.updatedAt DESC, ranch.id DESC) AS rowNumber
                FROM MemberRanch membership
                JOIN membership.ranch ranch
                WHERE membership.member.id = :memberId
            ) pageRows ON pageRows.rowNumber > :offset AND pageRows.rowNumber <= :lastRowNumber
            ORDER BY pageRows.updatedAt DESC, pageRows.ranchId DESC
            """)
    List<RanchListRow> findRanchPage(
            @Param("memberId") long memberId, @Param("offset") long offset,
            @Param("lastRowNumber") long lastRowNumber);

    /**
     * 요청 회원이 참여 중인 Ranch의 기본 정보와 팀원을 함께 조회한다.
     * @param memberId 인증된 Skillherd 회원 ID
     * @param ranchId 조회할 Ranch ID
     * @return 멤버십 ID 순으로 정렬한 Ranch 상세 조회 행
     */
    @Query("""
            SELECT new com.skillherdbe.domain.ranch.repository.RanchDetailRow(
                ranch.id, ranch.name, ranch.description, ranch.githubRepositoryId, ranch.githubRepositoryName,
                ranch.githubRepositoryUrl, ranchMember.id, ranchMember.githubLogin, ranchMember.name,
                ranchMember.avatarUrl, membership.role, membership.id
            )
            FROM MemberRanch membership
            JOIN membership.ranch ranch
            JOIN membership.member ranchMember
            WHERE ranch.id = :ranchId
              AND EXISTS (
                  SELECT 1 FROM MemberRanch requester
                  WHERE requester.ranch.id = ranch.id AND requester.member.id = :memberId
              )
            ORDER BY membership.id ASC
            """)
    List<RanchDetailRow> findDetailForMember(@Param("memberId") long memberId, @Param("ranchId") long ranchId);

    /**
     * 요청 회원이 참여 중인 Ranch의 팀원을 멤버십 ID 순으로 조회한다.
     * @param requesterId 인증된 Skillherd 회원 ID
     * @param ranchId 조회할 Ranch ID
     * @return 참여 중인 팀원 조회 행
     */
    @Query("""
            SELECT new com.skillherdbe.domain.ranch.repository.RanchMemberRow(
                ranchMember.id, ranchMember.githubLogin, ranchMember.name, ranchMember.avatarUrl,
                membership.role, membership.id
            )
            FROM MemberRanch membership
            JOIN membership.member ranchMember
            WHERE membership.ranch.id = :ranchId
              AND EXISTS (
                  SELECT 1 FROM MemberRanch requester
                  WHERE requester.ranch.id = :ranchId AND requester.member.id = :requesterId
              )
            ORDER BY membership.id ASC
            """)
    List<RanchMemberRow> findMembersForMember(@Param("requesterId") long requesterId, @Param("ranchId") long ranchId);
}

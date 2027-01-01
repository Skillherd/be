package com.skillherdbe.domain.ranch.repository;

import com.skillherdbe.domain.ranch.entity.MemberRanch;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberRanchRepository extends JpaRepository<MemberRanch, Long> {

    /**
     * 대상 Ranch에 참여 중인 요청자의 역할을 조회한다.
     * @param ranchId 대상 Ranch ID
     * @param memberId 인증된 회원 ID
     * @return 요청자의 Ranch 권한
     */
    @Query("""
            SELECT membership.role FROM MemberRanch membership
            WHERE membership.ranch.id = :ranchId AND membership.member.id = :memberId
            """)
    Optional<RanchRole> findRoleByRanchIdAndMemberId(@Param("ranchId") long ranchId, @Param("memberId") long memberId);

    /**
     * 후보 회원 중 해당 Ranch에 참여 중인 회원 ID를 조회한다.
     * @param ranchId 대상 Ranch ID
     * @param memberIds 후보 Skillherd 회원 ID
     * @return 이미 참여 중인 후보 회원 ID
     */
    @Query("""
            SELECT membership.member.id FROM MemberRanch membership
            WHERE membership.ranch.id = :ranchId AND membership.member.id IN :memberIds
            """)
    Set<Long> findExistingMemberIds(@Param("ranchId") long ranchId, @Param("memberIds") Collection<Long> memberIds);

    /**
     * Ranch에 참여 중인 대상 회원의 멤버십을 조회한다.
     * @param ranchId 대상 Ranch ID
     * @param memberId 대상 Skillherd 회원 ID
     * @return 대상 회원의 Ranch 멤버십
     */
    @Query("""
            SELECT membership FROM MemberRanch membership
            WHERE membership.ranch.id = :ranchId AND membership.member.id = :memberId
            """)
    Optional<MemberRanch> findByRanchIdAndMemberId(@Param("ranchId") long ranchId, @Param("memberId") long memberId);

    /**
     * Ranch에서 특정 역할을 가진 멤버십 수를 조회한다.
     * @param ranchId 대상 Ranch ID
     * @param role 조회할 역할
     * @return 해당 역할을 가진 멤버십 수
     */
    @Query("""
            SELECT COUNT(membership.id) FROM MemberRanch membership
            WHERE membership.ranch.id = :ranchId AND membership.role = :role
            """)
    long countByRanchIdAndRole(@Param("ranchId") long ranchId, @Param("role") RanchRole role);

    /**
     * Ranch에 속한 멤버십을 삭제한다.
     * @param ranchId 삭제할 Ranch ID
     */
    @Modifying
    @Query("DELETE FROM MemberRanch membership WHERE membership.ranch.id = :ranchId")
    void deleteAllByRanchId(@Param("ranchId") long ranchId);
}

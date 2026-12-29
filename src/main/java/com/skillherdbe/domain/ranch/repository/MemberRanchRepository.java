package com.skillherdbe.domain.ranch.repository;

import com.skillherdbe.domain.ranch.entity.MemberRanch;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import java.util.Optional;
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
     * Ranch에 속한 멤버십을 삭제한다.
     * @param ranchId 삭제할 Ranch ID
     */
    @Modifying
    @Query("DELETE FROM MemberRanch membership WHERE membership.ranch.id = :ranchId")
    void deleteAllByRanchId(@Param("ranchId") long ranchId);
}

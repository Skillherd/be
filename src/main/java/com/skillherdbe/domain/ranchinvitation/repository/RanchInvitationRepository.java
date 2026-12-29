package com.skillherdbe.domain.ranchinvitation.repository;

import com.skillherdbe.domain.ranchinvitation.entity.RanchInvitation;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface RanchInvitationRepository extends Repository<RanchInvitation, Long> {

    /**
     * Ranch에 속한 초대를 삭제한다.
     * @param ranchId 삭제할 Ranch ID
     */
    @Modifying
    @Query("DELETE FROM RanchInvitation invitation WHERE invitation.ranch.id = :ranchId")
    void deleteAllByRanchId(@Param("ranchId") long ranchId);
}

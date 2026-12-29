package com.skillherdbe.domain.ranch.repository;

import com.skillherdbe.domain.ranch.entity.Ranch;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RanchRepository extends JpaRepository<Ranch, Long> {

    /**
     * Ranch 또는 하위 레코드를 변경하기 전에 Ranch 행에 쓰기 락을 건다.
     * @param ranchId 변경할 Ranch ID
     * @return 쓰기 락을 획득한 Ranch
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT ranch FROM Ranch ranch WHERE ranch.id = :ranchId")
    Optional<Ranch> findByIdForUpdate(@Param("ranchId") long ranchId);
}

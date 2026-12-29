package com.skillherdbe.domain.ranch.repository;

import com.skillherdbe.domain.ranch.entity.Ranch;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RanchRepository extends JpaRepository<Ranch, Long> {
}

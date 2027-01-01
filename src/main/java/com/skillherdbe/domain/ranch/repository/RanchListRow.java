package com.skillherdbe.domain.ranch.repository;

import com.skillherdbe.domain.ranch.entity.RanchRole;
import java.time.LocalDateTime;

public record RanchListRow(
        Long ranchId,
        String name,
        String description,
        String githubRepositoryName,
        String githubRepositoryUrl,
        RanchRole myRole,
        LocalDateTime updatedAt,
        long totalCount
) {
}

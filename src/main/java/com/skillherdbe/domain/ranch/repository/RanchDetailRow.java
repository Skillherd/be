package com.skillherdbe.domain.ranch.repository;

import com.skillherdbe.domain.ranch.entity.RanchRole;

public record RanchDetailRow(
        long ranchId,
        String ranchName,
        String description,
        String githubRepositoryId,
        String githubRepositoryName,
        String githubRepositoryUrl,
        long memberId,
        String githubLogin,
        String memberName,
        String avatarUrl,
        RanchRole role,
        long membershipId
) {
}

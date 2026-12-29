package com.skillherdbe.domain.ranch.repository;

import com.skillherdbe.domain.ranch.entity.RanchRole;

public record RanchMemberRow(
        long memberId,
        String githubLogin,
        String name,
        String avatarUrl,
        RanchRole role,
        long membershipId
) {
}

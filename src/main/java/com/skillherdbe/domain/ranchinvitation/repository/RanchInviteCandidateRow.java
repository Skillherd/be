package com.skillherdbe.domain.ranchinvitation.repository;

import com.skillherdbe.domain.ranch.entity.RanchRole;

public record RanchInviteCandidateRow(
        RanchRole requesterRole,
        Long memberId,
        String githubLogin,
        String name,
        String avatarUrl,
        String publicEmail
) {
}

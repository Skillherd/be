package com.skillherdbe.domain.ranchinvitation.repository;

public record RanchInvitationDecisionRecipientRow(
        Long invitedByMemberId,
        Long ranchId,
        String targetName,
        String targetGithubLogin
) {
}

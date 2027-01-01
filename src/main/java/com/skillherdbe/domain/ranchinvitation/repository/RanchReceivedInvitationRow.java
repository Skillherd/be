package com.skillherdbe.domain.ranchinvitation.repository;

import com.skillherdbe.domain.ranch.entity.RanchRole;
import java.time.LocalDateTime;

public record RanchReceivedInvitationRow(
        Long invitationId,
        Long ranchId,
        String ranchName,
        String ranchDescription,
        Long invitedByMemberId,
        String invitedByGithubLogin,
        String invitedByName,
        RanchRole role,
        LocalDateTime createdAt,
        LocalDateTime expiresAt,
        boolean watched,
        LocalDateTime watchedAt,
        boolean refused,
        LocalDateTime refusedAt
) {
}

package com.skillherdbe.domain.alarm.dto;

import lombok.Builder;

@Builder
public record RanchInvitationDecidedSseDto(
        String invitationId,
        String ranchId,
        Decision decision,
        String targetGithubName,
        String message
) {

    public static RanchInvitationDecidedSseDto create(
            Long invitationId, Long ranchId, Decision decision, String targetGithubName
    ) {
        String action = switch (decision) {
            case ACCEPTED -> "수락";
            case REFUSED -> "거절";
        };
        return RanchInvitationDecidedSseDto.builder()
                .invitationId(invitationId.toString())
                .ranchId(ranchId.toString())
                .decision(decision)
                .targetGithubName(targetGithubName)
                .message("%s님이 초대를 %s했습니다.".formatted(targetGithubName, action))
                .build();
    }

    public enum Decision {
        ACCEPTED,
        REFUSED
    }
}

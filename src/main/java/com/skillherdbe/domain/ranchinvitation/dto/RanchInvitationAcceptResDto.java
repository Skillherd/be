package com.skillherdbe.domain.ranchinvitation.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.global.response.UtcLocalDateTimeSerializer;
import java.time.LocalDateTime;
import lombok.Builder;
import tools.jackson.databind.annotation.JsonSerialize;

@Builder
public record RanchInvitationAcceptResDto(
        Long invitationId,
        Long ranchId,
        Long memberId,
        RanchRole role,
        @JsonProperty("isAccepted") boolean isAccepted,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class) LocalDateTime acceptedAt
) {
    public static RanchInvitationAcceptResDto create(
            Long invitationId, Long ranchId, Long memberId, RanchRole role, LocalDateTime acceptedAt
    ) {
        return RanchInvitationAcceptResDto.builder()
                .invitationId(invitationId)
                .ranchId(ranchId)
                .memberId(memberId)
                .role(role)
                .isAccepted(true)
                .acceptedAt(acceptedAt)
                .build();
    }
}

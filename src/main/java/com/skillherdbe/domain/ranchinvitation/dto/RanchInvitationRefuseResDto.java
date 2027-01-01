package com.skillherdbe.domain.ranchinvitation.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.skillherdbe.global.response.UtcLocalDateTimeSerializer;
import java.time.LocalDateTime;
import lombok.Builder;
import tools.jackson.databind.annotation.JsonSerialize;

@Builder
public record RanchInvitationRefuseResDto(
        Long invitationId,
        @JsonProperty("isRefused") boolean isRefused,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class) LocalDateTime refusedAt
) {
    public static RanchInvitationRefuseResDto create(Long invitationId, LocalDateTime refusedAt) {
        return RanchInvitationRefuseResDto.builder()
                .invitationId(invitationId)
                .isRefused(true)
                .refusedAt(refusedAt)
                .build();
    }
}

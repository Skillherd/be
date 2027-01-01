package com.skillherdbe.domain.ranchinvitation.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.global.response.UtcLocalDateTimeSerializer;
import java.time.LocalDateTime;
import lombok.Builder;
import tools.jackson.databind.annotation.JsonSerialize;

@Builder
public record RanchInvitationCreateResDto(
        Long invitationId,
        Long ranchId,
        Long invitedByMemberId,
        Long targetMemberId,
        RanchRole role,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class) LocalDateTime createdAt,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class) LocalDateTime expiresAt,
        @JsonProperty("isWatched") boolean isWatched,
        @JsonInclude(JsonInclude.Include.ALWAYS)
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class) LocalDateTime watchedAt,
        @JsonProperty("isAccepted") boolean isAccepted,
        @JsonInclude(JsonInclude.Include.ALWAYS)
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class) LocalDateTime acceptedAt,
        @JsonProperty("isRefused") boolean isRefused,
        @JsonInclude(JsonInclude.Include.ALWAYS)
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class) LocalDateTime refusedAt
) {
}

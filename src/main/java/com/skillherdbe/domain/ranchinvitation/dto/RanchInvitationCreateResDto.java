package com.skillherdbe.domain.ranchinvitation.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import java.time.Instant;
import lombok.Builder;

@Builder
public record RanchInvitationCreateResDto(
        Long invitationId,
        Long ranchId,
        Long invitedByMemberId,
        Long targetMemberId,
        RanchRole role,
        Instant createdAt,
        Instant expiresAt,
        @JsonProperty("isWatched") boolean isWatched,
        @JsonInclude(JsonInclude.Include.ALWAYS) Instant watchedAt,
        @JsonProperty("isAccepted") boolean isAccepted,
        @JsonInclude(JsonInclude.Include.ALWAYS) Instant acceptedAt,
        @JsonProperty("isRefused") boolean isRefused,
        @JsonInclude(JsonInclude.Include.ALWAYS) Instant refusedAt
) {
}

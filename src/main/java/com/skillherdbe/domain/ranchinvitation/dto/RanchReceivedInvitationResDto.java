package com.skillherdbe.domain.ranchinvitation.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.global.response.UtcLocalDateTimeSerializer;
import java.time.LocalDateTime;
import lombok.Builder;
import tools.jackson.databind.annotation.JsonSerialize;

@Builder
public record RanchReceivedInvitationResDto(
        Long invitationId,
        RanchSummary ranch,
        InviterSummary invitedBy,
        RanchRole role,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class) LocalDateTime createdAt,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class) LocalDateTime expiresAt,
        @JsonProperty("isWatched") boolean isWatched,
        @JsonInclude(JsonInclude.Include.ALWAYS)
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class) LocalDateTime watchedAt,
        @JsonProperty("isRefused") boolean isRefused,
        @JsonInclude(JsonInclude.Include.ALWAYS)
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class) LocalDateTime refusedAt
) {
    public record RanchSummary(
            Long ranchId,
            String name,
            @JsonInclude(JsonInclude.Include.ALWAYS) String description
    ) {
    }

    public record InviterSummary(
            Long memberId,
            String githubLogin,
            @JsonInclude(JsonInclude.Include.ALWAYS) String name
    ) {
    }
}

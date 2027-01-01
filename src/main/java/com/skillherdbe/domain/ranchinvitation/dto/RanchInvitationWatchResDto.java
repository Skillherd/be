package com.skillherdbe.domain.ranchinvitation.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.skillherdbe.global.response.UtcLocalDateTimeSerializer;
import java.time.LocalDateTime;
import lombok.Builder;
import tools.jackson.databind.annotation.JsonSerialize;

@Builder
public record RanchInvitationWatchResDto(
        Long invitationId,
        @JsonProperty("isWatched") boolean isWatched,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class) LocalDateTime watchedAt
) {
    public static RanchInvitationWatchResDto create(Long invitationId, boolean isWatched, LocalDateTime watchedAt) {
        return RanchInvitationWatchResDto.builder()
                .invitationId(invitationId)
                .isWatched(isWatched)
                .watchedAt(watchedAt)
                .build();
    }
}

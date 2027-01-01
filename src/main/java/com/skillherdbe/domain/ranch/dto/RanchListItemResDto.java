package com.skillherdbe.domain.ranch.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.global.response.UtcLocalDateTimeSerializer;
import java.time.LocalDateTime;
import lombok.Builder;
import tools.jackson.databind.annotation.JsonSerialize;

@Builder
public record RanchListItemResDto(
        long ranchId,
        String name,
        @JsonInclude(JsonInclude.Include.ALWAYS) String description,
        GithubRepository githubRepository,
        RanchRole myRole,
        @JsonSerialize(using = UtcLocalDateTimeSerializer.class) LocalDateTime updatedAt
) {
    public record GithubRepository(String fullName, String htmlUrl) {
    }
}

package com.skillherdbe.domain.ranch.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import java.time.Instant;
import lombok.Builder;

@Builder
public record RanchListItemResDto(
        long ranchId,
        String name,
        @JsonInclude(JsonInclude.Include.ALWAYS) String description,
        GithubRepository githubRepository,
        RanchRole myRole,
        Instant updatedAt
) {
    public record GithubRepository(String fullName, String htmlUrl) {
    }
}

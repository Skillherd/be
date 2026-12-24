package com.skillherdbe.domain.auth.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;

@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public record GithubUserResDto(
        Long id,
        String login,
        String name,
        @JsonProperty("avatar_url") String avatarUrl,
        String email
) {
}

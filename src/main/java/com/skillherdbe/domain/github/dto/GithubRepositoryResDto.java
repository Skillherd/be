package com.skillherdbe.domain.github.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;

@Builder
public record GithubRepositoryResDto(
        long repositoryId,
        String fullName,
        String htmlUrl,
        @JsonProperty("private") boolean privateRepository
) {
    public static GithubRepositoryResDto create(long repositoryId, String fullName, String htmlUrl,
            boolean privateRepository) {
        return GithubRepositoryResDto.builder()
                .repositoryId(repositoryId)
                .fullName(fullName)
                .htmlUrl(htmlUrl)
                .privateRepository(privateRepository)
                .build();
    }
}

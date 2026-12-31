package com.skillherdbe.domain.ranchinvitation.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import lombok.Builder;

@Builder
public record RanchInviteCandidatesResDto(List<Candidate> candidates) {

    public record Candidate(
            long memberId,
            String githubLogin,
            @JsonInclude(JsonInclude.Include.ALWAYS) String name,
            @JsonInclude(JsonInclude.Include.ALWAYS) String avatarUrl,
            @JsonInclude(JsonInclude.Include.ALWAYS) String publicEmail
    ) {
    }
}

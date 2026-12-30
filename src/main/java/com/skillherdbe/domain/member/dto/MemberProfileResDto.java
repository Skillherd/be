package com.skillherdbe.domain.member.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;

@Builder
public record MemberProfileResDto(
        Long memberId,
        Long githubId,
        String githubLogin,
        @JsonInclude(JsonInclude.Include.ALWAYS) String name,
        @JsonInclude(JsonInclude.Include.ALWAYS) String avatarUrl,
        @JsonInclude(JsonInclude.Include.ALWAYS) String email
) {
}

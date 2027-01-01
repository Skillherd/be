package com.skillherdbe.domain.ranch.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.global.response.UtcLocalDateTimeSerializer;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Builder;
import tools.jackson.databind.annotation.JsonSerialize;

@Builder
public record RanchDetailResDto(
        long ranchId,
        String name,
        @JsonInclude(JsonInclude.Include.ALWAYS) String description,
        GithubRepository githubRepository,
        int memberCount,
        List<RanchMember> members,
        @JsonInclude(JsonInclude.Include.ALWAYS) Integer sharedSkillCount,
        @JsonInclude(JsonInclude.Include.ALWAYS) List<SharedSkill> sharedSkillList,
        @JsonInclude(JsonInclude.Include.ALWAYS) ProcessingInspection processingInspection,
        @JsonInclude(JsonInclude.Include.ALWAYS) LatestInspectionResult latestInspectionResult
) {
    public record GithubRepository(String fullName, String htmlUrl, boolean connected) {
    }

    public record RanchMember(
            long memberId,
            String githubLogin,
            @JsonInclude(JsonInclude.Include.ALWAYS) String name,
            @JsonInclude(JsonInclude.Include.ALWAYS) String avatarUrl,
            RanchRole role
    ) {
    }

    public record SharedSkill(long skillId, String name, String description, Long createdById, String createdByName) {
    }

    public record ProcessingInspection(
            long inspectionId, String status, int targetSkillCount, int completedSkillCount,
            @JsonSerialize(using = UtcLocalDateTimeSerializer.class) LocalDateTime requestedAt
    ) {
    }

    public record LatestInspectionResult(
            long inspectionId,
            Integer conflictingPolicyCount,
            Integer duplicatePolicyCount,
            int beforeInspectionSkillCount,
            Integer afterInspectionSkillCount
    ) {
    }
}

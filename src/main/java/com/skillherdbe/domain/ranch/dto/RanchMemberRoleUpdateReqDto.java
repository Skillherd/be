package com.skillherdbe.domain.ranch.dto;

import com.skillherdbe.domain.ranch.entity.RanchRole;
import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.annotation.JsonDeserialize;

public record RanchMemberRoleUpdateReqDto(
        @NotNull @JsonDeserialize(using = RanchRoleDeserializer.class) RanchRole role
) {
}

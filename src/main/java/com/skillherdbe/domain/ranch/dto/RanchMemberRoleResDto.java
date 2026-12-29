package com.skillherdbe.domain.ranch.dto;

import com.skillherdbe.domain.ranch.entity.RanchRole;
import lombok.Builder;

@Builder
public record RanchMemberRoleResDto(long ranchId, long memberId, RanchRole role) {
}

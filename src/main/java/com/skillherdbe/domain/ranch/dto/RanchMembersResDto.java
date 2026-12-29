package com.skillherdbe.domain.ranch.dto;

import java.util.List;
import lombok.Builder;

@Builder
public record RanchMembersResDto(List<RanchDetailResDto.RanchMember> members) {
}

package com.skillherdbe.domain.ranchinvitation.dto;

import java.util.List;
import lombok.Builder;

@Builder
public record RanchInvitationBatchCreateResDto(List<RanchInvitationCreateResDto> created, Counts counts) {

    public static RanchInvitationBatchCreateResDto create(
            List<RanchInvitationCreateResDto> created, int alreadyMembers, int alreadyInvited, int unregistered
    ) {
        return RanchInvitationBatchCreateResDto.builder()
                .created(created)
                .counts(new Counts(created.size(), alreadyMembers, alreadyInvited, unregistered))
                .build();
    }

    public record Counts(int created, int alreadyMembers, int alreadyInvited, int unregistered) {
    }
}

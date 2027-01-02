package com.skillherdbe.domain.ranchinvitation.dto;

import lombok.Builder;

@Builder
public record RanchInvitationUnreadCountResDto(long unreadCount) {

    public static RanchInvitationUnreadCountResDto create(long unreadCount) {
        return RanchInvitationUnreadCountResDto.builder()
                .unreadCount(unreadCount)
                .build();
    }
}

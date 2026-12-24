package com.skillherdbe.domain.auth.dto;

import lombok.Builder;

@Builder
public record AuthExchangeResDto(String accessToken) {

    public static AuthExchangeResDto create(String accessToken) {
        return AuthExchangeResDto.builder()
                .accessToken(accessToken)
                .build();
    }

    @Override
    public String toString() {
        return "AuthExchangeResDto";
    }
}

package com.skillherdbe.domain.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record AuthExchangeReqDto(
        @NotBlank(message = "로그인 코드를 입력해 주세요.")
        @Pattern(regexp = "[A-Za-z0-9_-]{43}", message = "로그인 코드 형식이 올바르지 않습니다.")
        String loginCode
) {

    @Override
    public String toString() {
        return "AuthExchangeReqDto";
    }
}

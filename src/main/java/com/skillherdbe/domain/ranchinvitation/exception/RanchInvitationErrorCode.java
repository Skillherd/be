package com.skillherdbe.domain.ranchinvitation.exception;

import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum RanchInvitationErrorCode implements ErrorCode {

    ALREADY_PROCESSED(HttpStatus.CONFLICT, "이미 처리된 초대입니다.");

    private final HttpStatus status;
    private final String message;

    @Override
    public String getCode() {
        return CommonErrorCode.CONFLICT.getCode();
    }
}

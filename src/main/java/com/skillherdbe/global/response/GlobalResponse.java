package com.skillherdbe.global.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.skillherdbe.global.exception.ErrorCode;
import lombok.Builder;

@Builder
public record GlobalResponse<T>(
        String status,
        String code,
        String message,
        @JsonInclude(JsonInclude.Include.NON_NULL) T data
) {

    public static <T> GlobalResponse<T> success(T data) {
        return success(200, "요청을 처리했습니다.", data);
    }

    public static <T> GlobalResponse<T> success(String message, T data) {
        return success(200, message, data);
    }

    public static <T> GlobalResponse<T> success(int statusCode, String message, T data) {
        return new GlobalResponse<>("SUCCESS", String.valueOf(statusCode), message, data);
    }

    public static <T> GlobalResponse<T> error(ErrorCode errorCode) {
        return error(errorCode, null);
    }

    public static <T> GlobalResponse<T> error(ErrorCode errorCode, T data) {
        return new GlobalResponse<>("FAIL", errorCode.getCode(), errorCode.getMessage(), data);
    }

    public static <T> GlobalResponse<T> error(int statusCode, String message) {
        return new GlobalResponse<>("FAIL", String.valueOf(statusCode), message, null);
    }
}

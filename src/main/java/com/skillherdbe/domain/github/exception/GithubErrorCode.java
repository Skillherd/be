package com.skillherdbe.domain.github.exception;

import com.skillherdbe.global.exception.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum GithubErrorCode implements ErrorCode {

    GITHUB_API_UNAVAILABLE(HttpStatus.BAD_GATEWAY, "GitHub API 요청을 처리할 수 없습니다.");

    private final HttpStatus status;
    private final String message;

    @Override
    public String getCode() {
        return name();
    }
}

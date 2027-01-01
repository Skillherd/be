package com.skillherdbe.domain.auth.oauth;

import com.skillherdbe.domain.auth.config.GithubOAuthProperties;
import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import jakarta.servlet.http.HttpSession;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;


/**
 * 깃허브 OAuth 로그인 시도 시 Session Attribute를 저장하는 클래스
 * synchronized와 Web session mutex를 활용해서 동시성을 처리한다.
 * 각 브라우저 세션(HttpSession)별로 데이터를 저장
 */
@Component
@RequiredArgsConstructor
public class GithubOAuthAttemptStore {

    private static final String SESSION_ATTRIBUTE = GithubOAuthAttemptStore.class.getName() + ".ATTEMPT";

    private final GithubOAuthProperties properties;
    private final Clock authClock;

    public void save(HttpSession session, OAuth2AuthorizationRequest authorizationRequest) {
        synchronized (WebUtils.getSessionMutex(session)) {
            LocalDateTime now = LocalDateTime.ofInstant(authClock.instant(), ZoneOffset.UTC);
            LoginAttempt attempt = new LoginAttempt(authorizationRequest, now.plus(properties.attemptTtl()));
            session.setAttribute(SESSION_ATTRIBUTE, attempt);
        }
    }

    public OAuth2AuthorizationRequest consume(HttpSession session, String state) {
        if (session == null) {
            throw new CustomException(CommonErrorCode.INVALID_REQUEST);
        }

        synchronized (WebUtils.getSessionMutex(session)) {
            LoginAttempt attempt = (LoginAttempt) session.getAttribute(SESSION_ATTRIBUTE);
            if (attempt == null) {
                throw new CustomException(CommonErrorCode.INVALID_REQUEST);
            }
            LocalDateTime now = LocalDateTime.ofInstant(authClock.instant(), ZoneOffset.UTC);
            if (!attempt.expiresAt().isAfter(now)) {
                session.removeAttribute(SESSION_ATTRIBUTE);
                throw new CustomException(CommonErrorCode.INVALID_REQUEST);
            }
            if (!attempt.authorizationRequest().getState().equals(state)) {
                throw new CustomException(CommonErrorCode.INVALID_REQUEST);
            }
            session.removeAttribute(SESSION_ATTRIBUTE);
            return attempt.authorizationRequest();
        }
    }

    // 로그인 시도 1건을 저장하는 Class. 내부적으로 state, code_verifier, expiresAt 등을 저장하고 있다.
    private record LoginAttempt(OAuth2AuthorizationRequest authorizationRequest, LocalDateTime expiresAt) {
    }
}

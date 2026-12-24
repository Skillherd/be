package com.skillherdbe.domain.auth.oauth;

import jakarta.servlet.http.HttpSession;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

@Component
public class LoginCodeStore {

    private static final String SESSION_ATTRIBUTE = LoginCodeStore.class.getName() + ".PENDING";
    private static final Duration LOGIN_CODE_TTL = Duration.ofSeconds(60);

    /**
     * 로그인한 브라우저의 세션에 가장 최근 교환 코드와 회원 ID를 보관한다.
     *
     * @param session 콜백 검증에 사용한 브라우저 세션
     * @param loginCode 생성한 로그인 교환 코드
     * @param memberId Skillherd 내부 회원 ID
     */
    public void save(HttpSession session, String loginCode, Long memberId) {
        synchronized (WebUtils.getSessionMutex(session)) {
            PendingLoginCode pending = new PendingLoginCode(loginCode, memberId, Instant.now().plus(LOGIN_CODE_TTL));
            session.setAttribute(SESSION_ATTRIBUTE, pending);
        }
    }

    private record PendingLoginCode(String code, Long memberId, Instant expiresAt) {
    }
}

package com.skillherdbe.domain.auth.oauth;

import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import jakarta.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

@Component
@RequiredArgsConstructor
public class LoginCodeStore {

    private static final String SESSION_ATTRIBUTE = LoginCodeStore.class.getName() + ".PENDING";
    private static final Duration LOGIN_CODE_TTL = Duration.ofSeconds(60);

    private final Clock authClock;

    /**
     * 로그인한 브라우저의 세션에 가장 최근 교환 코드와 회원 ID를 보관한다.
     *
     * @param session 콜백 검증에 사용한 브라우저 세션
     * @param loginCode 생성한 로그인 교환 코드
     * @param memberId Skillherd 내부 회원 ID
     */
    public void save(HttpSession session, String loginCode, Long memberId) {
        synchronized (WebUtils.getSessionMutex(session)) {
            LocalDateTime now = LocalDateTime.ofInstant(authClock.instant(), ZoneOffset.UTC);
            PendingLoginCode pending = new PendingLoginCode(loginCode, memberId, now.plus(LOGIN_CODE_TTL));
            session.setAttribute(SESSION_ATTRIBUTE, pending);
        }
    }

    /**
     * 세션의 로그인 교환 코드를 검증하고 한 번만 사용할 수 있도록 제거한다.
     *
     * @param session 교환 요청의 세션 쿠키에 연결된 세션
     * @param loginCode 프론트에서 제출한 로그인 교환 코드
     * @return 교환 코드에 연결된 Skillherd 내부 회원 ID
     */
    public Long consume(HttpSession session, String loginCode) {
        if (session == null) {
            throw new CustomException(CommonErrorCode.INVALID_REQUEST);
        }

        try {
            synchronized (WebUtils.getSessionMutex(session)) {
                PendingLoginCode pending = (PendingLoginCode) session.getAttribute(SESSION_ATTRIBUTE);
                if (pending == null) {
                    throw new CustomException(CommonErrorCode.INVALID_REQUEST);
                }
                LocalDateTime now = LocalDateTime.ofInstant(authClock.instant(), ZoneOffset.UTC);
                if (!pending.expiresAt().isAfter(now)) {
                    session.removeAttribute(SESSION_ATTRIBUTE);
                    throw new CustomException(CommonErrorCode.INVALID_REQUEST);
                }
                if (!MessageDigest.isEqual(pending.code().getBytes(StandardCharsets.US_ASCII),
                        loginCode.getBytes(StandardCharsets.US_ASCII))) {
                    throw new CustomException(CommonErrorCode.INVALID_REQUEST);
                }

                session.removeAttribute(SESSION_ATTRIBUTE);
                return pending.memberId();
            }
        } catch (IllegalStateException exception) {
            throw new CustomException(CommonErrorCode.INVALID_REQUEST);
        }
    }

    private record PendingLoginCode(String code, Long memberId, LocalDateTime expiresAt) {
    }
}

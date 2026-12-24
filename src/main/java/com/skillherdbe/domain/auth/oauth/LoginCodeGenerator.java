package com.skillherdbe.domain.auth.oauth;

import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.stereotype.Component;

@Component
public class LoginCodeGenerator {

    private static final int CODE_BYTE_LENGTH = 32;
    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();

    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * 리다이렉트 쿼리에 사용할 로그인 교환 코드를 생성한다.
     *
     * @return 패딩 없는 Base64 URL-safe 로그인 코드
     */
    public String generate() {
        byte[] bytes = new byte[CODE_BYTE_LENGTH];
        secureRandom.nextBytes(bytes);
        return URL_ENCODER.encodeToString(bytes);
    }
}

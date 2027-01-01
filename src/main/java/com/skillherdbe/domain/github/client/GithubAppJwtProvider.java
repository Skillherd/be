package com.skillherdbe.domain.github.client;

import com.skillherdbe.domain.github.config.GithubAppProperties;
import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import java.security.PrivateKey;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Date;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ssl.pem.PemContent;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Slf4j
@Component
@RequiredArgsConstructor
public class GithubAppJwtProvider {

    private final GithubAppProperties properties;
    private final Clock clock;

    /**
     * GitHub App 개인키로 설치 API 호출용 JWT를 서명한다.
     * @return GitHub App을 인증하는 Bearer 토큰
     */
    public String createToken() {
        if (!StringUtils.hasText(properties.clientId()) || !StringUtils.hasText(properties.privateKey())) {
            log.warn("GitHub App Client ID 또는 개인키가 설정되지 않았습니다.");
            throw new CustomException(CommonErrorCode.INTERNAL_SERVER_ERROR);
        }

        try {
            String pem = properties.privateKey().replace("\\r\\n", "\n").replace("\\n", "\n");
            PrivateKey privateKey = PemContent.of(pem).getPrivateKey();
            LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
            return Jwts.builder()
                    .issuer(properties.clientId())
                    .issuedAt(Date.from(now.minusSeconds(60).toInstant(ZoneOffset.UTC)))
                    .expiration(Date.from(now.plusSeconds(540).toInstant(ZoneOffset.UTC)))
                    .signWith(privateKey, Jwts.SIG.RS256)
                    .compact();
        } catch (IllegalArgumentException | IllegalStateException | JwtException exception) {
            log.warn("GitHub App JWT 발급 실패 | {}", exception.getClass().getSimpleName());
            throw new CustomException(CommonErrorCode.INTERNAL_SERVER_ERROR);
        }
    }
}

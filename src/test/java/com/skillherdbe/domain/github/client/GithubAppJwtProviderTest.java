package com.skillherdbe.domain.github.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.skillherdbe.domain.github.config.GithubAppProperties;
import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import java.security.KeyPair;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GithubAppJwtProviderTest {

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("환경변수의 PEM 개인키로 GitHub App JWT를 서명한다")
    void 앱_JWT_서명_성공(boolean escapedNewlines) {
        // given
        KeyPair keyPair = Jwts.SIG.RS256.keyPair().build();
        String encodedKey = Base64.getMimeEncoder(64, new byte[]{'\n'})
                .encodeToString(keyPair.getPrivate().getEncoded());
        String pem = "-----BEGIN PRIVATE KEY-----\n" + encodedKey + "\n-----END PRIVATE KEY-----\n";
        String privateKey = escapedNewlines ? pem.replace("\n", "\\n") : pem;
        LocalDateTime now = LocalDateTime.parse("2026-12-29T00:00:00");
        GithubAppJwtProvider provider = new GithubAppJwtProvider(
                new GithubAppProperties("test-app-client-id", privateKey),
                Clock.fixed(now.toInstant(ZoneOffset.UTC), ZoneOffset.ofHours(9)));

        // when
        String token = provider.createToken();
        Jws<Claims> signedClaims = Jwts.parser()
                .verifyWith(keyPair.getPublic())
                .clock(() -> Date.from(now.toInstant(ZoneOffset.UTC)))
                .build()
                .parseSignedClaims(token);

        // then
        assertThat(signedClaims.getHeader().getAlgorithm()).isEqualTo("RS256");
        assertThat(signedClaims.getPayload().getIssuer()).isEqualTo("test-app-client-id");
        assertThat(signedClaims.getPayload().getIssuedAt())
                .isEqualTo(Date.from(now.minusSeconds(60).toInstant(ZoneOffset.UTC)));
        assertThat(signedClaims.getPayload().getExpiration())
                .isEqualTo(Date.from(now.plusSeconds(540).toInstant(ZoneOffset.UTC)));
    }

    @Test
    @DisplayName("개인키 설정이 없으면 공통 내부 서버 오류를 반환한다")
    void 앱_JWT_서명_실패_개인키_설정_없음() {
        // given
        GithubAppJwtProvider provider = new GithubAppJwtProvider(
                new GithubAppProperties("test-app-client-id", ""), Clock.systemUTC());

        // when / then
        assertThatExceptionOfType(CustomException.class).isThrownBy(provider::createToken)
                .satisfies(exception -> assertThat(exception.getErrorCode()).isEqualTo(
                        CommonErrorCode.INTERNAL_SERVER_ERROR));
    }
}

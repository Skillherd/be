package com.skillherdbe.global.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

class JwtProviderTest {

    private static final String SECRET = "MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=";
    private final JwtProvider jwtProvider = new JwtProvider(SECRET, "skillherd-test", Duration.ofMinutes(30));

    @Test
    @DisplayName("발급한 토큰으로 내부 회원 ID와 권한을 확인한다")
    void 회원_인증_정보_조회_성공() {
        // given
        String token = jwtProvider.createAccessToken(7L, List.of("ROLE_USER", "ROLE_ADMIN"));

        // when
        Authentication authentication = jwtProvider.getAuthentication(token);

        // then
        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(authentication.getPrincipal()).isEqualTo(7L);
        assertThat(authentication.getCredentials()).isNull();
        assertThat(authentication.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_USER", "ROLE_ADMIN");
    }

    @Test
    @DisplayName("토큰을 검증해 인증 정보와 원래 만료 시각을 반환한다")
    void 인증_결과의_만료_시각_조회_성공() {
        // given
        Instant issuedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant expiresAt = issuedAt.plusSeconds(90);
        String token = Jwts.builder()
                .issuer("skillherd-test").subject("7")
                .issuedAt(Date.from(issuedAt)).expiration(Date.from(expiresAt))
                .claim("token_type", "access").claim("authorities", List.of("ROLE_USER"))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET)), Jwts.SIG.HS256)
                .compact();

        // when
        JwtProvider.AccessTokenAuthentication accessToken = jwtProvider.authenticateAccessToken(token);

        // then
        assertThat(accessToken.authentication().getPrincipal()).isEqualTo(7L);
        assertThat(accessToken.expiresAt()).isEqualTo(expiresAt);
    }

    @Test
    @DisplayName("다른 발급자의 토큰으로 인증할 수 없다")
    void 인증_실패_발급자_불일치() {
        // given
        JwtProvider anotherIssuer = new JwtProvider(SECRET, "another-service", Duration.ofMinutes(30));
        String token = anotherIssuer.createAccessToken(7L);

        // when / then
        assertThatThrownBy(() -> jwtProvider.getAuthentication(token))
                .isInstanceOfSatisfying(CustomException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_TOKEN));
    }

    @Test
    @DisplayName("다른 서명 키로 발급한 토큰은 인증되지 않는다")
    void 인증_실패_서명_불일치() {
        // given
        String otherSecret = "YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXowMTIzNDU=";
        JwtProvider anotherProvider = new JwtProvider(otherSecret, "skillherd-test", Duration.ofMinutes(30));
        String token = anotherProvider.createAccessToken(7L);

        // when / then
        assertThatThrownBy(() -> jwtProvider.getAuthentication(token))
                .isInstanceOfSatisfying(CustomException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_TOKEN));
    }

    @Test
    @DisplayName("만료된 토큰을 별도의 오류 코드로 거절한다")
    void 인증_실패_만료된_토큰() {
        // given
        LocalDateTime issuedAt = LocalDateTime.parse("2020-01-01T00:00:00");
        String token = Jwts.builder()
                .issuer("skillherd-test").subject("7")
                .issuedAt(Date.from(issuedAt.toInstant(ZoneOffset.UTC)))
                .expiration(Date.from(issuedAt.plusMinutes(30).toInstant(ZoneOffset.UTC)))
                .claim("token_type", "access").claim("authorities", List.of("ROLE_USER"))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET)), Jwts.SIG.HS256)
                .compact();

        // when / then
        assertThatThrownBy(() -> jwtProvider.getAuthentication(token))
                .isInstanceOfSatisfying(CustomException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(CommonErrorCode.EXPIRED_TOKEN));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "invalid-token", "a.b.c"})
    @DisplayName("JWT 형식이 아닌 입력은 인증되지 않는다")
    void 인증_실패_잘못된_토큰_형식(String token) {
        // given / when / then
        assertThatThrownBy(() -> jwtProvider.getAuthentication(token))
                .isInstanceOfSatisfying(CustomException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_TOKEN));
    }

    @Test
    @DisplayName("Access Token이 아닌 토큰은 사용할 수 없다")
    void 인증_실패_토큰_종류_불일치() {
        // given
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        String token = Jwts.builder()
                .issuer("skillherd-test").subject("7")
                .issuedAt(Date.from(now.toInstant(ZoneOffset.UTC)))
                .expiration(Date.from(now.plusSeconds(1800).toInstant(ZoneOffset.UTC)))
                .claim("token_type", "refresh").claim("authorities", List.of("ROLE_USER"))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET)), Jwts.SIG.HS256)
                .compact();

        // when / then
        assertThatThrownBy(() -> jwtProvider.getAuthentication(token))
                .isInstanceOfSatisfying(CustomException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_TOKEN));
    }

    @Test
    @DisplayName("필수 만료 시각이 없는 토큰은 인증되지 않는다")
    void 인증_실패_만료_시각_누락() {
        // given
        String token = Jwts.builder()
                .issuer("skillherd-test").subject("7").issuedAt(new Date())
                .claim("token_type", "access").claim("authorities", List.of("ROLE_USER"))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET)), Jwts.SIG.HS256)
                .compact();

        // when / then
        assertThatThrownBy(() -> jwtProvider.getAuthentication(token))
                .isInstanceOfSatisfying(CustomException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_TOKEN));
    }
}

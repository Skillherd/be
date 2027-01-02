package com.skillherdbe.global.security;

import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

@Component
public class JwtProvider {

    private static final String TOKEN_TYPE = "token_type";
    private static final String ACCESS_TOKEN = "access";
    private static final String AUTHORITIES = "authorities";

    private final SecretKey secretKey;
    private final JwtParser jwtParser;
    private final String issuer;
    private final Duration accessTokenExpiration;

    public JwtProvider(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.issuer}") String issuer,
            @Value("${app.jwt.access-token-expiration}") Duration accessTokenExpiration
    ) {
        Assert.hasText(secret, "JWT_SECRET이 필요합니다.");
        Assert.hasText(issuer, "JWT_ISSUER가 필요합니다.");
        Assert.notNull(accessTokenExpiration, "JWT 만료 시간이 필요합니다.");
        Assert.isTrue(accessTokenExpiration.compareTo(Duration.ofSeconds(1)) >= 0,
                "JWT 만료 시간은 1초 이상이어야 합니다.");
        byte[] keyBytes = Decoders.BASE64.decode(secret);
        Assert.isTrue(keyBytes.length >= 32, "JWT_SECRET은 32바이트 이상의 키를 Base64로 인코딩한 값이어야 합니다.");
        this.secretKey = Keys.hmacShaKeyFor(keyBytes);
        this.issuer = issuer;
        this.accessTokenExpiration = accessTokenExpiration;
        this.jwtParser = Jwts.parser()
                .verifyWith(secretKey)
                .requireIssuer(issuer)
                .require(TOKEN_TYPE, ACCESS_TOKEN)
                .build();
    }

    /**
     * 일반 회원의 내부 식별자로 Access Token을 발급한다.
     * @param userId Skillherd 회원 식별자
     * @return 서명된 Access Token
     */
    public String createAccessToken(Long userId) {
        return createAccessToken(userId, List.of("ROLE_USER"));
    }

    /**
     * 서버에서 확인한 회원 식별자와 권한으로 Access Token을 발급한다.
     * @param userId Skillherd 회원 식별자
     * @param authorities 서버가 부여한 ROLE_ 형식의 권한 목록
     * @return 서명된 Access Token
     */
    public String createAccessToken(Long userId, Collection<String> authorities) {
        Assert.isTrue(userId != null && userId > 0, "회원 식별자는 양수여야 합니다.");
        Assert.notEmpty(authorities, "회원 권한이 필요합니다.");
        Assert.isTrue(authorities.stream().allMatch(this::isValidAuthority), "회원 권한 형식을 확인해 주세요.");
        LocalDateTime issuedAt = LocalDateTime.now(ZoneOffset.UTC);
        return Jwts.builder()
                .issuer(issuer)
                .subject(userId.toString())
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(issuedAt.toInstant(ZoneOffset.UTC)))
                .expiration(Date.from(issuedAt.plus(accessTokenExpiration).toInstant(ZoneOffset.UTC)))
                .claim(TOKEN_TYPE, ACCESS_TOKEN)
                .claim(AUTHORITIES, authorities.stream().distinct().toList())
                .signWith(secretKey, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * 토큰 서명과 필수 클레임을 확인하고 인증 객체를 생성한다.
     * @param token Bearer 접두사를 제외한 Access Token
     * @return 내부 회원 식별자와 검증된 권한을 가진 인증 객체
     */
    public Authentication getAuthentication(String token) {
        return authenticateAccessToken(token).authentication();
    }

    /**
     * 검증된 Access Token의 인증 정보와 만료 시각을 반환한다.
     * @param token Bearer 접두사를 제외한 Access Token
     * @return 인증 객체와 토큰의 만료 시각
     */
    public AccessTokenAuthentication authenticateAccessToken(String token) {
        try {
            Jws<Claims> signedClaims = jwtParser.parseSignedClaims(token);
            Claims claims = signedClaims.getPayload();
            if (!Jwts.SIG.HS256.getId().equals(signedClaims.getHeader().getAlgorithm())
                    || claims.getExpiration() == null || claims.getIssuedAt() == null) {
                throw new CustomException(CommonErrorCode.INVALID_TOKEN);
            }

            Long userId = Long.valueOf(claims.getSubject());
            List<?> claimedAuthorities = claims.get(AUTHORITIES, List.class);
            if (userId <= 0 || claimedAuthorities == null || claimedAuthorities.isEmpty()
                    || !claimedAuthorities.stream().allMatch(value ->
                    value instanceof String authority && isValidAuthority(authority))) {
                throw new CustomException(CommonErrorCode.INVALID_TOKEN);
            }
            List<SimpleGrantedAuthority> authorities = claimedAuthorities.stream()
                    .map(value -> new SimpleGrantedAuthority((String) value))
                    .distinct()
                    .toList();
            return new AccessTokenAuthentication(
                    UsernamePasswordAuthenticationToken.authenticated(userId, null, authorities),
                    claims.getExpiration().toInstant());
        } catch (ExpiredJwtException exception) {
            throw new CustomException(CommonErrorCode.EXPIRED_TOKEN);
        } catch (JwtException | IllegalArgumentException exception) {
            throw new CustomException(CommonErrorCode.INVALID_TOKEN);
        }
    }

    private boolean isValidAuthority(String authority) {
        return authority != null && authority.matches("ROLE_[A-Z][A-Z0-9_]*");
    }

    public record AccessTokenAuthentication(UsernamePasswordAuthenticationToken authentication, Instant expiresAt) {
    }
}

package com.skillherdbe.domain.member.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillherdbe.domain.member.entity.Member;
import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.global.security.JwtProvider;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class MemberControllerTest {

    private static final String ENDPOINT = "/api/v1/members/me";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JwtProvider jwtProvider;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    @Value("${app.jwt.issuer}")
    private String jwtIssuer;

    @Test
    @DisplayName("JWT의 회원 ID로 저장된 GitHub 프로필을 조회한다")
    void 로그인한_회원_정보_조회_성공() throws Exception {
        // given
        Member member = memberRepository.saveAndFlush(Member.builder()
                .githubId(12345678L)
                .githubLogin("herd-dev")
                .name("김하늘")
                .avatarUrl("https://example.com/avatar.png")
                .email("herd-dev@example.com")
                .build());
        entityManager.clear();
        String token = jwtProvider.createAccessToken(member.getId());

        // when
        ResultActions result = mockMvc.perform(get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));

        // then
        result.andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("""
                        {
                          "status": "SUCCESS",
                          "code": "200",
                          "message": "요청을 처리했습니다.",
                          "data": {
                            "memberId": %d,
                            "githubId": 12345678,
                            "githubLogin": "herd-dev",
                            "name": "김하늘",
                            "avatarUrl": "https://example.com/avatar.png",
                            "email": "herd-dev@example.com"
                          }
                        }
                        """.formatted(member.getId()), JsonCompareMode.STRICT));
    }

    @Test
    @DisplayName("이름, 아바타, 이메일이 없는 프로필은 각 필드를 null로 반환한다")
    void 선택_프로필_필드가_없는_회원_조회_성공() throws Exception {
        // given
        Member member = memberRepository.saveAndFlush(Member.builder()
                .githubId(87654321L)
                .githubLogin("no-public-profile")
                .build());
        entityManager.clear();
        String token = jwtProvider.createAccessToken(member.getId());

        // when
        ResultActions result = mockMvc.perform(get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));

        // then
        result.andExpect(status().isOk())
                .andExpect(content().json("""
                        {
                          "status": "SUCCESS",
                          "code": "200",
                          "message": "요청을 처리했습니다.",
                          "data": {
                            "memberId": %d,
                            "githubId": 87654321,
                            "githubLogin": "no-public-profile",
                            "name": null,
                            "avatarUrl": null,
                            "email": null
                          }
                        }
                        """.formatted(member.getId()), JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "Basic credentials")
    @DisplayName("Bearer 인증 헤더가 없으면 401 UNAUTHORIZED를 반환한다")
    void 회원_정보_조회_실패_Bearer_인증_헤더_누락(String authorization) throws Exception {
        // given
        HttpHeaders headers = new HttpHeaders();
        if (authorization != null) {
            headers.set(HttpHeaders.AUTHORIZATION, authorization);
        }

        // when
        ResultActions result = mockMvc.perform(get(ENDPOINT).headers(headers));

        // then
        result.andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.status").value("FAIL"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.data").doesNotHaveJsonPath());
    }

    @Test
    @DisplayName("잘못된 Bearer 토큰이면 401 INVALID_TOKEN을 반환한다")
    void 회원_정보_조회_실패_잘못된_토큰() throws Exception {
        // given
        String authorization = "Bearer invalid-token";

        // when
        ResultActions result = mockMvc.perform(get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, authorization));

        // then
        result.andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.status").value("FAIL"))
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"))
                .andExpect(jsonPath("$.data").doesNotHaveJsonPath());
    }

    @Test
    @DisplayName("만료된 Bearer 토큰이면 401 EXPIRED_TOKEN을 반환한다")
    void 회원_정보_조회_실패_토큰_만료() throws Exception {
        // given
        LocalDateTime issuedAt = LocalDateTime.parse("2020-01-01T00:00:00");
        String token = Jwts.builder()
                .issuer(jwtIssuer)
                .subject("7")
                .issuedAt(Date.from(issuedAt.toInstant(ZoneOffset.UTC)))
                .expiration(Date.from(issuedAt.plusSeconds(1800).toInstant(ZoneOffset.UTC)))
                .claim("token_type", "access")
                .claim("authorities", List.of("ROLE_USER"))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtSecret)), Jwts.SIG.HS256)
                .compact();

        // when
        ResultActions result = mockMvc.perform(get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));

        // then
        result.andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(content().json("""
                        {
                          "status": "FAIL",
                          "code": "EXPIRED_TOKEN",
                          "message": "인증 토큰이 만료되었습니다."
                        }
                        """, JsonCompareMode.STRICT));
    }

    @Test
    @DisplayName("유효한 토큰에 해당하는 회원이 없으면 404 NOT_FOUND를 반환한다")
    void 회원_정보_조회_실패_회원_없음() throws Exception {
        // given
        String token = jwtProvider.createAccessToken(Long.MAX_VALUE);

        // when
        ResultActions result = mockMvc.perform(get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));

        // then
        result.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value("FAIL"))
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.data").doesNotHaveJsonPath());
    }
}

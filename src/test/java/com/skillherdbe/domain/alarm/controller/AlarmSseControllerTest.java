package com.skillherdbe.domain.alarm.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillherdbe.domain.alarm.service.BrowserSsePublishService;
import com.skillherdbe.domain.alarm.store.BrowserSseStore;
import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import com.skillherdbe.global.security.JwtProvider;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AlarmSseControllerTest {

    private static final String ENDPOINT = "/api/v1/ranch-invitations/events";
    private static final Long MEMBER_ID = 7L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtProvider jwtProvider;

    @Autowired
    private BrowserSsePublishService browserSsePublishService;

    @MockitoSpyBean
    private BrowserSseStore browserSseStore;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    @Value("${app.jwt.issuer}")
    private String jwtIssuer;

    @LocalServerPort
    private int port;

    @Test
    @DisplayName("인증된 회원의 스트림에 초대 갱신 이벤트를 보내고 비동기로 완료한다")
    void 회원의_SSE_이벤트_전송과_완료_성공() throws Exception {
        // given
        String token = jwtProvider.createAccessToken(MEMBER_ID);

        // when
        MvcResult stream = mockMvc.perform(subscribe(token))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(content().string(startsWith(": connected\n\n")))
                .andReturn();

        // then
        List<?> emitters = (List<?>) connections().get(MEMBER_ID);
        assertThat(emitters).hasSize(1);
        SseEmitter emitter = (SseEmitter) emitters.getFirst();
        try {
            browserSsePublishService.publishRanchInvitationCreatedEvent(MEMBER_ID);
            await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                    assertThat(stream.getResponse().getContentAsString(StandardCharsets.UTF_8))
                            .containsPattern("event: ?ranch-invitations\\.changed\ndata: ?\\{\"scope\":\"received\"\\}\n\n"));
        } finally {
            emitter.complete();
            mockMvc.perform(asyncDispatch(stream)).andExpect(status().isOk());
        }
    }

    @Test
    @DisplayName("실제 HTTP 스트림은 Access Token이 만료되면 종료되고 회원 항목이 제거된다")
    void SSE_자체_타임아웃_후_연결_정리_성공() throws Exception {
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()) {
            // given
            Instant expiresAt = Instant.now().plusSeconds(5).truncatedTo(ChronoUnit.SECONDS);
            HttpRequest subscription = HttpRequest.newBuilder(URI.create("http://localhost:" + port + ENDPOINT))
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenExpiringAt(expiresAt))
                    .header(HttpHeaders.ACCEPT, MediaType.TEXT_EVENT_STREAM_VALUE)
                    .GET()
                    .build();

            // when
            CompletableFuture<HttpResponse<String>> stream = client.sendAsync(subscription,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            try {
                HttpResponse<String> response = stream.get(12, TimeUnit.SECONDS);

                // then
                assertThat(response.statusCode()).isEqualTo(200);
                assertThat(response.body()).startsWith(": connected\n\n");
                assertThat(connections().containsKey(MEMBER_ID)).isFalse();
            } finally {
                stream.cancel(true);
            }
        }
    }

    @Test
    @DisplayName("인증 정보가 없거나 토큰이 유효하지 않으면 스트림 대신 401을 반환한다")
    void SSE_연결_실패_JWT_인증_오류() throws Exception {
        // given / when / then
        expectUnauthorized(get(ENDPOINT).accept(MediaType.TEXT_EVENT_STREAM), "UNAUTHORIZED");
        expectUnauthorized(subscribe("invalid-token"), "INVALID_TOKEN");
        expectUnauthorized(subscribe(tokenExpiringAt(Instant.now().minusSeconds(10))), "EXPIRED_TOKEN");
        assertThat(connections().containsKey(MEMBER_ID)).isFalse();
    }

    @Test
    @DisplayName("SSE를 허용하지 않는 Accept 헤더에는 406을 반환한다")
    void SSE_연결_실패_지원하지_않는_Accept() throws Exception {
        // given
        String token = jwtProvider.createAccessToken(MEMBER_ID);

        // when / then
        mockMvc.perform(get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.code").value("NOT_ACCEPTABLE"));
    }

    @Test
    @DisplayName("스트림 초기화 실패에는 500 JSON 오류 응답을 반환한다")
    void SSE_연결_실패_스트림_초기화_오류() throws Exception {
        // given
        String token = jwtProvider.createAccessToken(MEMBER_ID);
        doThrow(new CustomException(CommonErrorCode.INTERNAL_SERVER_ERROR))
                .when(browserSseStore).open(eq(MEMBER_ID), any(Instant.class));

        // when / then
        mockMvc.perform(subscribe(token))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("INTERNAL_SERVER_ERROR"));
    }

    private MockHttpServletRequestBuilder subscribe(String token) {
        return get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .accept(MediaType.TEXT_EVENT_STREAM);
    }

    private void expectUnauthorized(MockHttpServletRequestBuilder requestBuilder, String errorCode) throws Exception {
        mockMvc.perform(requestBuilder)
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.code").value(errorCode));
    }

    private String tokenExpiringAt(Instant expiresAt) {
        return Jwts.builder()
                .issuer(jwtIssuer)
                .subject(MEMBER_ID.toString())
                .issuedAt(Date.from(expiresAt.minusSeconds(60)))
                .expiration(Date.from(expiresAt))
                .claim("token_type", "access")
                .claim("authorities", List.of("ROLE_USER"))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtSecret)), Jwts.SIG.HS256)
                .compact();
    }

    private Map<?, ?> connections() {
        return (Map<?, ?>) ReflectionTestUtils.getField(browserSseStore, "emittersByMember");
    }
}

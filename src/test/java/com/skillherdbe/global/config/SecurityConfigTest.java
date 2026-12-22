package com.skillherdbe.global.config;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillherdbe.global.response.GlobalResponse;
import com.skillherdbe.global.security.JwtProvider;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(SecurityConfigTest.FixtureConfiguration.class)
class SecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtProvider jwtProvider;

    @Test
    @DisplayName("인증 정보가 없으면 공통 형식의 401을 반환한다")
    void API_접근_실패_인증_정보_없음() throws Exception {
        // given / when / then
        mockMvc.perform(get("/test/secure"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.status").value("FAIL"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    @DisplayName("Bearer 토큰으로 인증하며 세션 쿠키를 만들지 않는다")
    void JWT로_API_접근_성공() throws Exception {
        // given
        String token = jwtProvider.createAccessToken(7L);

        // when / then
        mockMvc.perform(get("/test/secure").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data").value(7))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        mockMvc.perform(get("/test/secure"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("유효하지 않은 Bearer 토큰은 필터에서 공통 형식으로 거절한다")
    void API_접근_실패_잘못된_토큰() throws Exception {
        // given / when / then
        mockMvc.perform(get("/test/secure").header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value("FAIL"))
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
    }

    @Test
    @DisplayName("회원에게 허용되지 않은 작업은 공통 형식의 403을 반환한다")
    void API_접근_실패_권한_부족() throws Exception {
        // given
        String token = jwtProvider.createAccessToken(7L);

        // when / then
        mockMvc.perform(get("/test/admin").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("허용된 프론트엔드의 인증 헤더 preflight 요청을 허용한다")
    void CORS_사전_요청_성공() throws Exception {
        // given / when / then
        mockMvc.perform(options("/test/secure")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS, "Authorization"))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
    }

    @Test
    @DisplayName("허용 목록에 없는 출처의 요청을 거절한다")
    void CORS_사전_요청_실패_허용되지_않은_출처() throws Exception {
        // given / when / then
        mockMvc.perform(options("/test/secure")
                        .header(HttpHeaders.ORIGIN, "https://unlisted.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    @DisplayName("Swagger UI와 JWT 인증 명세를 비로그인 상태에서 조회한다")
    void Swagger_문서_조회_성공() throws Exception {
        // given / when / then
        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Skillherd API"))
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                .andExpect(jsonPath("$.security[0].bearerAuth").isArray());
    }

    @Test
    @DisplayName("입력 검증 실패를 필드별 오류로 반환한다")
    void 요청_실패_필수_입력값_누락() throws Exception {
        // given
        String token = jwtProvider.createAccessToken(7L);

        // when / then
        mockMvc.perform(post("/test/validation")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.data.name").value("이름을 입력해 주세요."));
    }

    @Test
    @DisplayName("지원하지 않는 요청 메서드는 Allow 헤더와 함께 405를 반환한다")
    void 요청_실패_지원하지_않는_메서드() throws Exception {
        // given
        String token = jwtProvider.createAccessToken(7L);

        // when / then
        mockMvc.perform(post("/test/secure").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string(HttpHeaders.ALLOW, containsString("GET")))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    @DisplayName("지원하지 않는 본문 형식은 공통 형식의 415로 응답한다")
    void 요청_실패_지원하지_않는_본문_형식() throws Exception {
        // given
        String token = jwtProvider.createAccessToken(7L);

        // when / then
        mockMvc.perform(post("/test/validation")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.TEXT_PLAIN).content("name"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    @Test
    @DisplayName("컨트롤러의 내부 오류를 인증 오류로 바꾸지 않는다")
    void 요청_실패_내부_오류() throws Exception {
        // given
        String token = jwtProvider.createAccessToken(7L);

        // when / then
        mockMvc.perform(get("/test/failure").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_SERVER_ERROR"))
                .andExpect(jsonPath("$.message").value("요청 처리 중 오류가 발생했습니다."))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FixtureConfiguration {

        @Bean
        TestController testController() {
            return new TestController();
        }
    }

    @RestController
    static class TestController {

        @GetMapping("/test/secure")
        GlobalResponse<Long> secure(@AuthenticationPrincipal Long userId) {
            return GlobalResponse.success(userId);
        }

        @GetMapping("/test/admin")
        @PreAuthorize("hasRole('ADMIN')")
        GlobalResponse<Void> admin() {
            return GlobalResponse.success(null);
        }

        @PostMapping(value = "/test/validation", consumes = MediaType.APPLICATION_JSON_VALUE)
        GlobalResponse<String> validation(@Valid @RequestBody ValidationRequest request) {
            return GlobalResponse.success(request.name());
        }

        @GetMapping("/test/failure")
        GlobalResponse<Void> failure() {
            throw new IllegalStateException("internal-only-detail");
        }
    }

    record ValidationRequest(@NotBlank(message = "이름을 입력해 주세요.") String name) {
    }
}

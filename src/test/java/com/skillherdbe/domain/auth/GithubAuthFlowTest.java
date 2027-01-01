package com.skillherdbe.domain.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.skillherdbe.domain.auth.config.GithubOAuthProperties;
import com.skillherdbe.domain.auth.dto.GithubUserResDto;
import com.skillherdbe.domain.auth.oauth.GithubOAuthClient;
import com.skillherdbe.domain.member.entity.Member;
import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import com.skillherdbe.global.security.JwtProvider;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpSessionEvent;
import jakarta.servlet.http.HttpSessionIdListener;
import jakarta.servlet.http.HttpSessionListener;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@ActiveProfiles("test")
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.datasource.url=jdbc:h2:mem:skillherd-auth-flow;MODE=PostgreSQL;DB_CLOSE_DELAY=-1"
)
class GithubAuthFlowTest {

    private static final String START_PATH = "/api/v1/auth/github";
    private static final String CALLBACK_PATH = START_PATH + "/callback";
    private static final String EXCHANGE_PATH = "/api/v1/auth/exchange";
    private static final String SESSION_COOKIE = "JSESSIONID";
    private static final String CSRF_COOKIE = "XSRF-TOKEN";
    private static final String CSRF_HEADER = "X-XSRF-TOKEN";
    private static final String GITHUB_CODE = "github-authorization-code";
    private static final String GITHUB_ACCESS_TOKEN = "github-access-token";
    private static final GithubUserResDto GITHUB_PROFILE = new GithubUserResDto(
            98_765L, "octocat", "GitHub User", "https://example.com/avatar.png", "octocat@example.com");
    private static final LocalDateTime LOGIN_TIME = LocalDateTime.parse("2026-01-01T00:00:00");
    private static final int CONCURRENT_REQUESTS = 5;
    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(30);

    @LocalServerPort
    private int port;

    @Autowired
    private GithubOAuthProperties githubProperties;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JwtProvider jwtProvider;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private SessionEvents sessionEvents;

    @MockitoBean
    private GithubOAuthClient githubOAuthClient;

    @MockitoBean(name = "authClock")
    private Clock authClock;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(HTTP_TIMEOUT)
            .build();

    @BeforeEach
    void setLoginTime() {
        given(authClock.instant()).willReturn(LOGIN_TIME.toInstant(ZoneOffset.UTC));
    }

    @AfterEach
    void cleanUp() {
        httpClient.close();
        sessionEvents.clear();
        memberRepository.deleteAll();
    }

    @Test
    @DisplayName("신규 GitHub 회원을 저장하고 그 회원의 JWT로 교환할 수 있는 로그인 코드를 발급한다")
    void 신규_회원_콜백_성공() throws Exception {
        // given
        stubGithubProfile(GITHUB_PROFILE);
        LoginAttempt attempt = startLogin();

        // when
        HttpResponse<String> response = send(callbackRequest(attempt, attempt.sessionId()));

        // then
        PendingExchange pending = pendingExchange(response);
        assertThat(pending.sessionId()).isNotEqualTo(attempt.sessionId());
        assertThat(sessionEvents.rotatedFrom).containsExactly(attempt.sessionId());
        Member member = findGithubMember();
        assertGithubProfile(member);
        assertJwtFor(exchange(pending), member.getId());
    }

    @Test
    @DisplayName("기존 GitHub 회원은 같은 내부 ID를 유지하며 프로필을 갱신한다")
    void 기존_회원_프로필_갱신_성공() throws Exception {
        // given
        Member existing = saveExistingMember();
        stubGithubProfile(GITHUB_PROFILE);
        LoginAttempt attempt = startLogin();

        // when
        HttpResponse<String> response = send(callbackRequest(attempt, attempt.sessionId()));

        // then
        assertThat(response.statusCode()).isEqualTo(302);
        Member updated = findGithubMember();
        assertThat(updated.getId()).isEqualTo(existing.getId());
        assertGithubProfile(updated);
    }

    @Test
    @DisplayName("같은 세션의 동일 콜백이 겹쳐도 회원 저장과 세션 ID 갱신, CSRF 쿠키 발급은 한 번이다")
    void 동일한_콜백_동시_요청_한_건만_성공() throws Exception {
        // given
        CountDownLatch githubRequestStarted = new CountDownLatch(1);
        CountDownLatch releaseGithubResponse = new CountDownLatch(1);
        given(githubOAuthClient.exchangeCode(any(), eq(GITHUB_CODE))).willAnswer(invocation -> {
            githubRequestStarted.countDown();
            assertThat(releaseGithubResponse.await(HTTP_TIMEOUT.toSeconds(), TimeUnit.SECONDS)).isTrue();
            return GITHUB_ACCESS_TOKEN;
        });
        given(githubOAuthClient.getUser(GITHUB_ACCESS_TOKEN)).willReturn(GITHUB_PROFILE);
        LoginAttempt attempt = startLogin();
        HttpRequest callback = callbackRequest(attempt, attempt.sessionId());

        // when
        CompletableFuture<HttpResponse<String>> first =
                httpClient.sendAsync(callback, HttpResponse.BodyHandlers.ofString());
        List<HttpResponse<String>> duplicates;
        try {
            // 최초 콜백의 GitHub 응답을 보류해 나머지가 세션 ID 갱신 전에 도착하게 한다.
            assertThat(githubRequestStarted.await(HTTP_TIMEOUT.toSeconds(), TimeUnit.SECONDS)).isTrue();
            List<CompletableFuture<HttpResponse<String>>> requests = IntStream.range(1, CONCURRENT_REQUESTS)
                    .mapToObj(index -> httpClient.sendAsync(callback, HttpResponse.BodyHandlers.ofString()))
                    .toList();
            duplicates = new ArrayList<>();
            for (CompletableFuture<HttpResponse<String>> request : requests) {
                duplicates.add(request.get(HTTP_TIMEOUT.toSeconds(), TimeUnit.SECONDS));
            }
        } finally {
            releaseGithubResponse.countDown();
        }
        HttpResponse<String> success = first.get(HTTP_TIMEOUT.toSeconds(), TimeUnit.SECONDS);

        // then
        assertThat(duplicates).hasSize(CONCURRENT_REQUESTS - 1);
        for (HttpResponse<String> duplicate : duplicates) {
            assertCallbackError(duplicate, CommonErrorCode.INVALID_REQUEST);
        }
        assertThat(pendingExchange(success).sessionId()).isNotEqualTo(attempt.sessionId());
        assertThat(sessionEvents.rotatedFrom).containsExactly(attempt.sessionId());
        assertGithubProfile(findGithubMember());
        verify(githubOAuthClient).exchangeCode(any(), eq(GITHUB_CODE));
        verify(githubOAuthClient).getUser(GITHUB_ACCESS_TOKEN);
    }

    @ParameterizedTest
    @EnumSource(value = SessionCookie.class, names = {"MISSING", "OTHER_BROWSER"})
    @DisplayName("세션이 없거나 다른 브라우저 세션이면 콜백을 거부한다")
    void 브라우저_세션_검증_실패(SessionCookie cookie) throws Exception {
        // given
        LoginAttempt attempt = startLogin();
        String sessionId = sessionIdFor(cookie, attempt.sessionId());

        // when
        HttpResponse<String> response = send(callbackRequest(attempt, sessionId));

        // then
        assertUnprocessedCallback(response, CommonErrorCode.INVALID_REQUEST);
    }

    @Test
    @DisplayName("다른 state를 거부한 뒤 같은 세션의 올바른 콜백을 처리한다")
    void 일치하지_않는_state_실패() throws Exception {
        // given
        LoginAttempt attempt = startLogin();
        LoginAttempt mismatchedAttempt = new LoginAttempt(attempt.sessionId(), attempt.state() + "-wrong");

        // when
        HttpResponse<String> response = send(callbackRequest(mismatchedAttempt, attempt.sessionId()));

        // then
        assertUnprocessedCallback(response, CommonErrorCode.INVALID_REQUEST);
        stubGithubProfile(GITHUB_PROFILE);
        assertThat(send(callbackRequest(attempt, attempt.sessionId())).statusCode()).isEqualTo(302);
    }

    @Test
    @DisplayName("OAuth 로그인 시도가 만료 시각에 도달하면 콜백을 거부한다")
    void 만료된_state_실패() throws Exception {
        // given
        LoginAttempt attempt = startLogin();
        given(authClock.instant()).willReturn(LOGIN_TIME.plus(githubProperties.attemptTtl()).toInstant(ZoneOffset.UTC));

        // when
        HttpResponse<String> response = send(callbackRequest(attempt, attempt.sessionId()));

        // then
        assertUnprocessedCallback(response, CommonErrorCode.INVALID_REQUEST);
    }

    @Test
    @DisplayName("성공 콜백을 갱신된 세션 쿠키로 다시 보내도 소비된 state를 거부한다")
    void 성공한_콜백_재사용_실패() throws Exception {
        // given
        stubGithubProfile(GITHUB_PROFILE);
        LoginAttempt attempt = startLogin();
        PendingExchange pending = pendingExchange(send(callbackRequest(attempt, attempt.sessionId())));
        Long memberId = findGithubMember().getId();

        // when
        HttpResponse<String> response = send(callbackRequest(attempt, pending.sessionId()));

        // then
        assertCallbackError(response, CommonErrorCode.INVALID_REQUEST);
        assertThat(sessionEvents.rotatedFrom).containsExactly(attempt.sessionId());
        assertThat(findGithubMember().getId()).isEqualTo(memberId);
        verify(githubOAuthClient).exchangeCode(any(), eq(GITHUB_CODE));
    }

    @Test
    @DisplayName("유효한 state로 권한 승인을 거부하면 회원을 저장하거나 교환 코드를 발급하지 않는다")
    void GitHub_권한_승인_거부_실패() throws Exception {
        // given
        LoginAttempt attempt = startLogin();

        // when
        HttpResponse<String> response =
                send(callbackRequest(attempt.sessionId(), attempt.state(), "error", "access_denied"));

        // then
        assertUnprocessedCallback(response, CommonErrorCode.FORBIDDEN);
    }

    @Test
    @DisplayName("GitHub 프로필 조회가 실패하면 회원을 저장하거나 로그인 세션을 갱신하지 않는다")
    void GitHub_프로필_조회_실패() throws Exception {
        // given
        given(githubOAuthClient.exchangeCode(any(), eq(GITHUB_CODE))).willReturn(GITHUB_ACCESS_TOKEN);
        given(githubOAuthClient.getUser(GITHUB_ACCESS_TOKEN))
                .willThrow(new CustomException(CommonErrorCode.INTERNAL_SERVER_ERROR));
        LoginAttempt attempt = startLogin();

        // when
        HttpResponse<String> response = send(callbackRequest(attempt, attempt.sessionId()));

        // then
        assertCallbackError(response, CommonErrorCode.INTERNAL_SERVER_ERROR);
        assertThat(sessionEvents.rotatedFrom).isEmpty();
        assertThat(memberRepository.count()).isZero();
    }

    @Test
    @DisplayName("H2 제약 조건 위반으로 프로필 저장이 실패하면 기존 회원이 보존된다")
    void 회원_프로필_저장_실패_롤백() throws Exception {
        // given
        Member existing = saveExistingMember();
        stubGithubProfile(new GithubUserResDto(GITHUB_PROFILE.id(), "db-rejected-login",
                GITHUB_PROFILE.name(), GITHUB_PROFILE.avatarUrl(), GITHUB_PROFILE.email()));
        LoginAttempt attempt = startLogin();
        jdbcTemplate.execute("""
                ALTER TABLE members ADD CONSTRAINT auth_test_reject_login
                CHECK (github_login <> 'db-rejected-login')
                """);

        try {
            // when
            HttpResponse<String> response = send(callbackRequest(attempt, attempt.sessionId()));

            // then
            assertCallbackError(response, CommonErrorCode.CONFLICT);
            assertThat(sessionEvents.rotatedFrom).isEmpty();
            Member unchanged = findGithubMember();
            assertThat(unchanged.getId()).isEqualTo(existing.getId());
            assertThat(unchanged.getGithubLogin()).isEqualTo(existing.getGithubLogin());
            assertThat(unchanged.getName()).isEqualTo(existing.getName());
            assertThat(unchanged.getAvatarUrl()).isEqualTo(existing.getAvatarUrl());
            assertThat(unchanged.getEmail()).isEqualTo(existing.getEmail());
        } finally {
            jdbcTemplate.execute("ALTER TABLE members DROP CONSTRAINT auth_test_reject_login");
        }
    }

    @Test
    @DisplayName("만료 전 로그인 코드를 교환하면 JWT를 반환하고 쿠키와 서버 세션을 종료한다")
    void 유효한_로그인_코드_교환_및_세션_종료_성공() throws Exception {
        // given
        PendingExchange pending = loginWithGithub();
        Long memberId = findGithubMember().getId();
        given(authClock.instant()).willReturn(LOGIN_TIME.plusSeconds(60).minusNanos(1).toInstant(ZoneOffset.UTC));

        // when
        HttpResponse<String> response = exchange(pending);

        // then
        assertJwtFor(response, memberId);
        assertExchangeSessionEnded(response, pending.sessionId());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "bad-csrf-token")
    @DisplayName("CSRF 헤더가 없거나 틀리면 거부하고 올바른 헤더로는 같은 코드를 교환한다")
    void CSRF_토큰_검증_실패(String csrfHeader) throws Exception {
        // given
        PendingExchange pending = loginWithGithub();
        Long memberId = findGithubMember().getId();

        // when
        HttpResponse<String> response = send(exchangeRequest(pending.sessionId(), pending.csrfToken(),
                csrfHeader, loginCodeBody(pending.loginCode())));

        // then
        assertExchangeError(response, CommonErrorCode.FORBIDDEN);
        assertThat(sessionEvents.destroyed).isEmpty();
        assertJwtFor(exchange(pending), memberId);
    }

    @ParameterizedTest
    @EnumSource(SessionCookie.class)
    @DisplayName("CSRF 검증을 통과해도 세션 쿠키가 없거나 회전 전 ID 또는 다른 브라우저 ID면 거부한다")
    void JWT_교환_세션_검증_실패(SessionCookie cookie) throws Exception {
        // given
        stubGithubProfile(GITHUB_PROFILE);
        LoginAttempt attempt = startLogin();
        PendingExchange pending = pendingExchange(send(callbackRequest(attempt, attempt.sessionId())));
        String sessionId = sessionIdFor(cookie, attempt.sessionId());

        // when
        HttpResponse<String> response = send(exchangeRequest(sessionId, pending.csrfToken(), pending.csrfToken(),
                loginCodeBody(pending.loginCode())));

        // then
        assertExchangeError(response, CommonErrorCode.INVALID_REQUEST);
        assertThat(sessionEvents.destroyed).isEmpty();
        assertJwtFor(exchange(pending), findGithubMember().getId());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"loginCode\":\" \"}", "{\"loginCode\":\"invalid!\"}"})
    @DisplayName("누락되거나 형식이 잘못된 로그인 코드를 거부해도 올바른 코드는 교환할 수 있다")
    void JWT_교환_로그인_코드_입력_검증_실패(String body) throws Exception {
        // given
        PendingExchange pending = loginWithGithub();

        // when
        HttpResponse<String> response = send(exchangeRequest(pending.sessionId(), pending.csrfToken(),
                pending.csrfToken(), body));

        // then
        assertExchangeError(response, CommonErrorCode.INVALID_REQUEST);
        assertJwtFor(exchange(pending), findGithubMember().getId());
    }

    @Test
    @DisplayName("형식이 맞아도 세션에 저장된 값과 다른 코드는 거부하고 올바른 코드는 교환한다")
    void JWT_교환_로그인_코드_불일치_실패() throws Exception {
        // given
        PendingExchange pending = loginWithGithub();
        String code = pending.loginCode();
        String mismatchedCode = (code.startsWith("A") ? "B" : "A") + code.substring(1);

        // when
        HttpResponse<String> response = send(exchangeRequest(pending.sessionId(), pending.csrfToken(),
                pending.csrfToken(), loginCodeBody(mismatchedCode)));

        // then
        assertExchangeError(response, CommonErrorCode.INVALID_REQUEST);
        assertJwtFor(exchange(pending), findGithubMember().getId());
    }

    @Test
    @DisplayName("로그인 코드 발급 후 60초가 되면 JWT 교환을 거부한다")
    void 만료된_로그인_코드_교환_실패() throws Exception {
        // given
        PendingExchange pending = loginWithGithub();
        given(authClock.instant()).willReturn(LOGIN_TIME.plusSeconds(60).toInstant(ZoneOffset.UTC));

        // when
        HttpResponse<String> response = exchange(pending);

        // then
        assertExchangeError(response, CommonErrorCode.INVALID_REQUEST);
        assertThat(sessionEvents.destroyed).isEmpty();
    }

    @Test
    @DisplayName("코드에 연결된 회원을 H2에서 삭제한 뒤에는 JWT를 발급하지 않는다")
    void 삭제된_회원의_로그인_코드_교환_실패() throws Exception {
        // given
        PendingExchange pending = loginWithGithub();
        memberRepository.deleteById(findGithubMember().getId());

        // when
        HttpResponse<String> response = exchange(pending);

        // then
        assertExchangeError(response, CommonErrorCode.NOT_FOUND);
        assertThat(memberRepository.count()).isZero();
    }

    @Test
    @DisplayName("같은 코드의 동시 교환과 후속 재요청 중 한 건만 JWT를 발급하고 세션을 종료한다")
    void 동일한_로그인_코드_동시_교환_한_건만_성공() throws Exception {
        // given
        PendingExchange pending = loginWithGithub();
        Long memberId = findGithubMember().getId();
        HttpRequest request = exchangeRequest(pending);
        CyclicBarrier startTogether = new CyclicBarrier(CONCURRENT_REQUESTS);

        // when
        List<HttpResponse<String>> responses = new ArrayList<>();
        try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<HttpResponse<String>>> requests = new ArrayList<>();
            for (int index = 0; index < CONCURRENT_REQUESTS; index++) {
                requests.add(threads.submit(() -> {
                    startTogether.await(HTTP_TIMEOUT.toSeconds(), TimeUnit.SECONDS);
                    return send(request);
                }));
            }
            for (Future<HttpResponse<String>> future : requests) {
                responses.add(future.get(HTTP_TIMEOUT.toSeconds(), TimeUnit.SECONDS));
            }
        }

        // then
        List<HttpResponse<String>> successes = responses.stream()
                .filter(response -> response.statusCode() == 200)
                .toList();
        assertThat(successes).hasSize(1);
        assertJwtFor(successes.getFirst(), memberId);
        assertThat(responses).filteredOn(response -> response.statusCode() != 200)
                .hasSize(CONCURRENT_REQUESTS - 1)
                .allSatisfy(response -> assertExchangeError(response, CommonErrorCode.INVALID_REQUEST));
        assertExchangeError(send(request), CommonErrorCode.INVALID_REQUEST);
        assertExchangeSessionEnded(successes.getFirst(), pending.sessionId());
    }

    private void stubGithubProfile(GithubUserResDto profile) {
        given(githubOAuthClient.exchangeCode(any(), eq(GITHUB_CODE))).willReturn(GITHUB_ACCESS_TOKEN);
        given(githubOAuthClient.getUser(GITHUB_ACCESS_TOKEN)).willReturn(profile);
    }

    private Member saveExistingMember() {
        return memberRepository.saveAndFlush(Member.builder()
                .githubId(GITHUB_PROFILE.id())
                .githubLogin("previous-login")
                .name("Previous Name")
                .avatarUrl("https://example.com/previous.png")
                .email("previous@example.com")
                .build());
    }

    private Member findGithubMember() {
        assertThat(memberRepository.count()).isEqualTo(1);
        return memberRepository.findByGithubId(GITHUB_PROFILE.id()).orElseThrow();
    }

    private void assertGithubProfile(Member member) {
        assertThat(member.getGithubLogin()).isEqualTo(GITHUB_PROFILE.login());
        assertThat(member.getName()).isEqualTo(GITHUB_PROFILE.name());
        assertThat(member.getAvatarUrl()).isEqualTo(GITHUB_PROFILE.avatarUrl());
        assertThat(member.getEmail()).isEqualTo(GITHUB_PROFILE.email());
    }

    private LoginAttempt startLogin() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri(START_PATH)).timeout(HTTP_TIMEOUT).GET().build();
        HttpResponse<String> response = send(request);
        assertThat(response.statusCode()).isEqualTo(302);
        return new LoginAttempt(cookie(response, SESSION_COOKIE).getValue(), queryParameter(response, "state"));
    }

    private HttpRequest callbackRequest(LoginAttempt attempt, String sessionId) {
        return callbackRequest(sessionId, attempt.state(), "code", GITHUB_CODE);
    }

    private HttpRequest callbackRequest(String sessionId, String state, String parameter, String value) {
        URI callbackUri = UriComponentsBuilder.fromUri(uri(CALLBACK_PATH))
                .queryParam(parameter, value)
                .queryParam("state", "{state}")
                .encode()
                .buildAndExpand(state)
                .toUri();
        HttpRequest.Builder request = HttpRequest.newBuilder(callbackUri).timeout(HTTP_TIMEOUT).GET();
        if (sessionId != null) {
            request.header("Cookie", SESSION_COOKIE + "=" + sessionId);
        }
        return request.build();
    }

    private PendingExchange loginWithGithub() throws Exception {
        stubGithubProfile(GITHUB_PROFILE);
        LoginAttempt attempt = startLogin();
        return pendingExchange(send(callbackRequest(attempt, attempt.sessionId())));
    }

    private PendingExchange pendingExchange(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(302);
        assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
        assertThat(response.headers().firstValue("Referrer-Policy")).contains("no-referrer");
        String code = queryParameter(response, "loginCode");
        assertThat(code).matches("[A-Za-z0-9_-]{43}");
        HttpCookie session = cookie(response, SESSION_COOKIE);
        HttpCookie csrf = cookie(response, CSRF_COOKIE);
        assertThat(session.getValue()).isNotBlank();
        assertThat(csrf.getValue()).isNotBlank();
        assertThat(session.isHttpOnly()).isTrue();
        assertThat(csrf.isHttpOnly()).isFalse();
        return new PendingExchange(session.getValue(), csrf.getValue(), code);
    }

    private String sessionIdFor(SessionCookie cookie, String originalSessionId) throws Exception {
        return switch (cookie) {
            case MISSING -> null;
            case ORIGINAL -> originalSessionId;
            case OTHER_BROWSER -> startLogin().sessionId();
        };
    }

    private HttpResponse<String> exchange(PendingExchange pending) throws Exception {
        return send(exchangeRequest(pending));
    }

    private HttpRequest exchangeRequest(PendingExchange pending) {
        return exchangeRequest(pending.sessionId(), pending.csrfToken(), pending.csrfToken(),
                loginCodeBody(pending.loginCode()));
    }

    private HttpRequest exchangeRequest(String sessionId, String csrfCookie, String csrfHeader, String body) {
        String cookies = CSRF_COOKIE + "=" + csrfCookie;
        if (sessionId != null) {
            cookies = SESSION_COOKIE + "=" + sessionId + "; " + cookies;
        }
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(EXCHANGE_PATH))
                .timeout(HTTP_TIMEOUT)
                .header("Content-Type", "application/json")
                .header("Cookie", cookies)
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (csrfHeader != null) {
            request.header(CSRF_HEADER, csrfHeader);
        }
        return request.build();
    }

    private String loginCodeBody(String loginCode) {
        return "{\"loginCode\":\"%s\"}".formatted(loginCode);
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }

    private HttpResponse<String> send(HttpRequest request) throws Exception {
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private String queryParameter(HttpResponse<String> response, String name) {
        URI location = URI.create(response.headers().firstValue("Location").orElseThrow());
        String value = UriComponentsBuilder.fromUri(location).build(true).getQueryParams().getFirst(name);
        assertThat(value).as("Location query parameter %s", name).isNotBlank();
        return UriUtils.decode(value, StandardCharsets.UTF_8);
    }

    private HttpCookie cookie(HttpResponse<String> response, String name) {
        List<HttpCookie> matching = response.headers().allValues("Set-Cookie").stream()
                .flatMap(header -> HttpCookie.parse(header).stream())
                .filter(cookie -> cookie.getName().equals(name))
                .toList();
        assertThat(matching).as("Set-Cookie %s", name).hasSize(1);
        return matching.getFirst();
    }

    private void assertUnprocessedCallback(HttpResponse<String> response, CommonErrorCode error) {
        assertCallbackError(response, error);
        assertThat(sessionEvents.rotatedFrom).isEmpty();
        assertThat(memberRepository.count()).isZero();
        verifyNoInteractions(githubOAuthClient);
    }

    private void assertCallbackError(HttpResponse<String> response, CommonErrorCode error) {
        assertError(response, error);
        assertThat(response.headers().firstValue("Location")).isEmpty();
        assertThat(response.headers().allValues("Set-Cookie")).isEmpty();
    }

    private void assertExchangeError(HttpResponse<String> response, CommonErrorCode error) {
        JsonNode body = assertError(response, error);
        assertThat(body.path("data").path("accessToken").isMissingNode()).isTrue();
    }

    private JsonNode assertError(HttpResponse<String> response, CommonErrorCode error) {
        assertThat(response.statusCode()).as("response body: %s", response.body()).isEqualTo(error.getStatus().value());
        JsonNode body = jsonMapper.readTree(response.body());
        assertThat(body.path("status").stringValue("")).isEqualTo("FAIL");
        assertThat(body.path("code").stringValue("")).isEqualTo(error.getCode());
        return body;
    }

    private void assertJwtFor(HttpResponse<String> response, Long memberId) {
        assertThat(response.statusCode()).as("response body: %s", response.body()).isEqualTo(200);
        JsonNode body = jsonMapper.readTree(response.body());
        assertThat(body.path("status").stringValue("")).isEqualTo("SUCCESS");
        String token = body.path("data").path("accessToken").stringValue("");
        assertThat(token).isNotBlank();
        assertThat(jwtProvider.getAuthentication(token).getPrincipal()).isEqualTo(memberId);
    }

    private void assertExchangeSessionEnded(HttpResponse<String> response, String sessionId) {
        assertThat(response.headers().firstValue("Cache-Control")).contains("no-store");
        HttpCookie session = cookie(response, SESSION_COOKIE);
        HttpCookie csrf = cookie(response, CSRF_COOKIE);
        assertThat(session.getMaxAge()).isZero();
        assertThat(session.getPath()).isEqualTo("/");
        assertThat(csrf.getMaxAge()).isZero();
        assertThat(csrf.getPath()).isEqualTo("/");
        assertThat(sessionEvents.destroyed).containsExactly(sessionId);
    }

    private enum SessionCookie {
        MISSING, ORIGINAL, OTHER_BROWSER
    }

    private record LoginAttempt(String sessionId, String state) {
    }

    private record PendingExchange(String sessionId, String csrfToken, String loginCode) {
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class SessionTestConfig {

        @Bean
        SessionEvents sessionEvents() {
            return new SessionEvents();
        }
    }

    private static final class SessionEvents implements HttpSessionListener, HttpSessionIdListener {

        private final Queue<HttpSession> created = new ConcurrentLinkedQueue<>();
        private final Queue<String> rotatedFrom = new ConcurrentLinkedQueue<>();
        private final Queue<String> destroyed = new ConcurrentLinkedQueue<>();

        @Override
        public void sessionCreated(HttpSessionEvent event) {
            created.add(event.getSession());
        }

        @Override
        public void sessionIdChanged(HttpSessionEvent event, String oldSessionId) {
            rotatedFrom.add(oldSessionId);
        }

        @Override
        public void sessionDestroyed(HttpSessionEvent event) {
            destroyed.add(event.getSession().getId());
        }

        private void clear() {
            for (HttpSession session : created) {
                try {
                    session.invalidate();
                } catch (IllegalStateException ignored) {
                    // 교환 요청에서 이미 종료된 세션이다.
                }
            }
            created.clear();
            rotatedFrom.clear();
            destroyed.clear();
        }
    }
}

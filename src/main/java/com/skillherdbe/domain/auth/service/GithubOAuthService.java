package com.skillherdbe.domain.auth.service;

import com.skillherdbe.domain.auth.config.GithubOAuthConfig;
import com.skillherdbe.domain.auth.config.GithubOAuthProperties;
import com.skillherdbe.domain.auth.dto.GithubOAuthCallbackReqDto;
import com.skillherdbe.domain.auth.dto.GithubUserResDto;
import com.skillherdbe.domain.auth.oauth.GithubOAuthAttemptStore;
import com.skillherdbe.domain.auth.oauth.GithubOAuthClient;
import com.skillherdbe.domain.auth.oauth.LoginCodeGenerator;
import com.skillherdbe.domain.auth.oauth.LoginCodeStore;
import com.skillherdbe.domain.member.service.MemberService;
import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.net.URI;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.stereotype.Service;
import org.springframework.util.MultiValueMap;
import org.springframework.web.util.UriComponentsBuilder;

@Slf4j
@Service
@RequiredArgsConstructor
public class GithubOAuthService {

    private final DefaultOAuth2AuthorizationRequestResolver githubAuthorizationRequestResolver;
    private final GithubOAuthAttemptStore attemptStore;
    private final GithubOAuthClient githubOAuthClient;
    private final MemberService memberService;
    private final LoginCodeGenerator loginCodeGenerator;
    private final LoginCodeStore loginCodeStore;
    private final GithubOAuthProperties properties;

    /**
     * GitHub 인가 URL을 만들고 브라우저 세션에 로그인 시도를 저장한다.
     * @param request 로그인 시작 요청
     * @return GitHub 인가 URL
     */
    public URI start(HttpServletRequest request) {
        log.info("[GithubOAuthService] 로그인 시도 생성 | start() - START");

        /*
         * 1. 인가 요청 생성과 임시 저장
         * Github 승인 화면으로 보낼 OAuth2AuthorizationRequest 요청 객체 생성
         * 인가 요청에는 브라우저로 보낼 state와 토큰 교환에 필요한 검증값이 들어 있다.
         */
        OAuth2AuthorizationRequest authorizationRequest =
                githubAuthorizationRequestResolver.resolve(request, GithubOAuthConfig.GITHUB_REGISTRATION_ID);
        if (authorizationRequest == null) {
            throw new CustomException(CommonErrorCode.INTERNAL_SERVER_ERROR);
        }
        URI authorizationUri = URI.create(authorizationRequest.getAuthorizationRequestUri());
        attemptStore.save(request.getSession(true), authorizationRequest);
            // GithubOAuthAttemptStore: Github 로그인 시작과 콜백 사이에 로그인 시도를 브라우저별 세션에 보관하는 클래스
            // request.getSession(true)으로 로그인 시도를 저장할 브라우저의 HttpSession을 가져온다(없으면 새로 만듦). 이 세션에 authorizationRequest 객체를 저장한다.
            // request.getSession(true)로 새 세션을 만들면, Tomcat이 응답에 Set-Cookie: JSESSIONID=abc를 넣는다. 이 쿠키로 나중에 getSession(false)로 바로 이 세션을 찾을 수 있는 것이다.

        log.info("[GithubOAuthService] 로그인 시도 생성 | start() - END");
        return authorizationUri;
    }

    /**
     * 승인 콜백을 확인하고 GitHub 계정을 회원에 연결한 뒤 로그인 교환 코드를 발급한다.
     * @param request 콜백을 보낸 브라우저 요청
     * @param query GitHub 승인 결과 쿼리
     * @return 로그인 교환 코드가 포함된 프론트엔드 완료 주소
     */
    public URI complete(HttpServletRequest request, MultiValueMap<String, String> query) {
        log.info("[GithubOAuthService] GitHub 인증 결과 처리 | complete() - START");

        /*
         * 1. 콜백 검증과 로그인 시도 소비
         * GitHub가 보낸 승인 거부도 로그인 시도가 확인된 뒤 처리한다.
         */
        GithubOAuthCallbackReqDto callback = GithubOAuthCallbackReqDto.from(query);
        HttpSession session = request.getSession(false);
        OAuth2AuthorizationRequest authorizationRequest = attemptStore.consume(session, callback.state());
        if ("access_denied".equals(callback.error())) {
            throw new CustomException(CommonErrorCode.FORBIDDEN);
        }
        if (callback.error() != null) {
            throw new CustomException(CommonErrorCode.INVALID_REQUEST);
        }

        /*
         * 2. GitHub 사용자 확인 및 회원 저장
         * GitHub 토큰은 이 요청의 사용자 조회에 사용한다. 회원 저장 트랜잭션은 조회 성공 후 시작한다.
         */
        String accessToken = githubOAuthClient.exchangeCode(authorizationRequest, callback.code());
        GithubUserResDto profile = githubOAuthClient.getUser(accessToken);
        Long memberId = memberService.registerOrUpdateGithubMember(
                profile.id(), profile.login(), profile.name(), profile.avatarUrl(), profile.email());

        /*
         * 3. 로그인 코드 발급 및 프론트엔드 이동 주소 생성
         * 세션 ID를 갱신하고, 회원 ID와 교환 코드를 콜백을 검증한 세션에 저장한다.
         * 브라우저가 이동할 완료 주소에 loginCode를 포함한다.
         */
        String loginCode = loginCodeGenerator.generate();
        URI redirectUri = UriComponentsBuilder.fromUri(properties.successRedirectUri())
                .replaceQueryParam("loginCode", loginCode)
                .build(true)
                .toUri();
        request.changeSessionId();
        loginCodeStore.save(session, loginCode, memberId);

        log.info("[GithubOAuthService] GitHub 인증 결과 처리 | complete() - END");
        return redirectUri;
    }
}

package com.skillherdbe.domain.auth.oauth;

import com.skillherdbe.domain.auth.dto.GithubTokenResDto;
import com.skillherdbe.domain.auth.dto.GithubUserResDto;
import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import java.io.IOException;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.core.endpoint.PkceParameterNames;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClient.RequestHeadersSpec;
import org.springframework.web.client.RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse;
import org.springframework.web.client.RestClientException;

@Slf4j
@RequiredArgsConstructor
public class GithubOAuthClient {

    private static final MediaType GITHUB_JSON = MediaType.parseMediaType("application/vnd.github+json");
    private static final Set<String> INVALID_CODE_ERRORS = Set.of("bad_verification_code", "invalid_grant");

    private final RestClient restClient;
    private final ClientRegistration registration;

    /**
     * GitHub가 발급한 인가 코드를 액세스 토큰으로 교환한다.
     * 로그인 시작 때 저장한 PKCE 검증값과 콜백 주소를 토큰 요청에 포함한다.
     *
     * @param authorizationRequest 로그인 시작 시 저장한 GitHub 인가 요청
     * @param code GitHub 콜백으로 받은 일회용 인가 코드
     * @return GitHub API 호출에 사용할 액세스 토큰
     * @throws CustomException PKCE 검증값이 없거나 토큰 교환에 실패한 경우
     */
    public String exchangeCode(OAuth2AuthorizationRequest authorizationRequest, String code) {
        String codeVerifier = authorizationRequest.getAttribute(PkceParameterNames.CODE_VERIFIER);
        if (!StringUtils.hasText(codeVerifier)) {
            throw new CustomException(CommonErrorCode.INTERNAL_SERVER_ERROR);
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add(OAuth2ParameterNames.CLIENT_ID, registration.getClientId());
        form.add(OAuth2ParameterNames.CLIENT_SECRET, registration.getClientSecret());
        form.add(OAuth2ParameterNames.CODE, code);
        form.add(OAuth2ParameterNames.REDIRECT_URI, authorizationRequest.getRedirectUri());
        form.add(PkceParameterNames.CODE_VERIFIER, codeVerifier);

        try {
            return restClient.post()
                    .uri(registration.getProviderDetails().getTokenUri())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(form)
                    .exchange((request, response) -> readAccessToken(response));
        } catch (RestClientException exception) {
            log.warn("GitHub 토큰 교환 요청 실패 | {}", exception.getClass().getSimpleName());
            throw new CustomException(CommonErrorCode.INTERNAL_SERVER_ERROR);
        }
    }

    /**
     * GitHub 액세스 토큰으로 현재 사용자의 프로필을 조회한다.
     * 회원 연결에 사용할 계정 ID와 로그인 이름의 유효성을 확인한다.
     *
     * @param accessToken 인가 코드 교환으로 받은 GitHub 액세스 토큰
     * @return 검증을 마친 GitHub 사용자 프로필
     * @throws CustomException 사용자 조회에 실패하거나 계정 식별자가 유효하지 않은 경우
     */
    public GithubUserResDto getUser(String accessToken) {
        try {
            RequestHeadersSpec<?> requestSpec = restClient.get()
                    .uri(registration.getProviderDetails().getUserInfoEndpoint().getUri());
            requestSpec.headers(headers -> headers.setBearerAuth(accessToken));
            requestSpec.accept(GITHUB_JSON);

            GithubUserResDto user = requestSpec.exchange((request, response) -> {
                if (!response.getStatusCode().is2xxSuccessful()) {
                    log.warn("GitHub 사용자 조회 실패 | HTTP {}", response.getStatusCode().value());
                    throw new CustomException(CommonErrorCode.INTERNAL_SERVER_ERROR);
                }
                return response.bodyTo(GithubUserResDto.class);
            });
            if (user == null || user.id() == null || user.id() <= 0
                    || !StringUtils.hasText(user.login()) || user.login().length() > 255) {
                log.warn("GitHub 사용자 응답에 유효한 계정 식별자가 없습니다.");
                throw new CustomException(CommonErrorCode.INTERNAL_SERVER_ERROR);
            }
            return user;
        } catch (RestClientException exception) {
            log.warn("GitHub 사용자 조회 요청 실패 | {}", exception.getClass().getSimpleName());
            throw new CustomException(CommonErrorCode.INTERNAL_SERVER_ERROR);
        }
    }

    /**
     * GitHub 토큰 교환 응답에서 유효한 Bearer 토큰을 추출한다.
     * HTTP 성공 응답에도 OAuth 오류가 포함될 수 있으므로 상태 코드와 본문을 모두 확인한다.
     *
     * @param response GitHub 토큰 엔드포인트의 HTTP 응답
     * @return 검증을 마친 GitHub 액세스 토큰
     * @throws CustomException 인가 코드 오류가 발생했거나 토큰 응답이 유효하지 않은 경우
     * @throws IOException HTTP 상태 코드를 읽는 중 입출력 오류가 발생한 경우
     */
    private String readAccessToken(ConvertibleClientHttpResponse response) throws IOException {
        HttpStatusCode status = response.getStatusCode();
        if (!status.is2xxSuccessful() && !status.is4xxClientError()) {
            log.warn("GitHub 토큰 교환 실패 | HTTP {}", status.value());
            throw new CustomException(CommonErrorCode.INTERNAL_SERVER_ERROR);
        }

        GithubTokenResDto token = response.bodyTo(GithubTokenResDto.class);
        if (token != null && token.error() != null && INVALID_CODE_ERRORS.contains(token.error())) {
            throw new CustomException(CommonErrorCode.INVALID_REQUEST);
        }
        if (!status.is2xxSuccessful() || token == null || StringUtils.hasText(token.error())
                || !"Bearer".equalsIgnoreCase(token.tokenType()) || !StringUtils.hasText(token.accessToken())
                || !token.accessToken().chars().allMatch(character -> character >= '!' && character <= '~')) {
            log.warn("GitHub 토큰 응답 처리 실패 | HTTP {}", status.value());
            throw new CustomException(CommonErrorCode.INTERNAL_SERVER_ERROR);
        }
        return token.accessToken();
    }
}

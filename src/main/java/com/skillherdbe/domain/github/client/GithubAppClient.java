package com.skillherdbe.domain.github.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.skillherdbe.domain.github.dto.GithubRepositoryResDto;
import com.skillherdbe.domain.github.exception.GithubErrorCode;
import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClient.RequestHeadersSpec;
import org.springframework.web.client.RestClientException;

@Slf4j
@RequiredArgsConstructor
public class GithubAppClient {

    private static final int GITHUB_PAGE_SIZE = 100;
    private static final Set<String> READ_PERMISSIONS = Set.of("read", "write", "admin");

    private final RestClient restClient;

    public List<Long> listInstallationIds(String appJwt) {
        log.debug("[GithubAppClient] 앱 설치 목록 조회 | listInstallationIds() - START");
        List<Installation> installations = collectPages(
                page -> getPage("/app/installations", appJwt, page, Installation[].class), Arrays::asList);

        if (installations.stream().anyMatch(installation -> !isPositive(installation.id()))) {
            throw invalidResponse();
        }
        List<Long> installationIds = installations.stream()
                .filter(installation -> installation.suspendedAt() == null)
                .map(Installation::id)
                .distinct()
                .toList();
        log.debug("[GithubAppClient] 앱 설치 목록 조회 | listInstallationIds() - END | count: {}",
                installationIds.size());
        return installationIds;
    }

    public String createInstallationToken(String appJwt, long installationId) {
        log.debug("[GithubAppClient] 설치 토큰 발급 | createInstallationToken() - START | installationId: {}",
                installationId);
        RequestHeadersSpec<?> request = restClient.post()
                .uri("/app/installations/{id}/access_tokens", installationId)
                .headers(headers -> headers.setBearerAuth(appJwt))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("permissions", Map.of("metadata", "read")));
        String token = exchange(request, InstallationToken.class, false).getBody().token();

        if (!StringUtils.hasText(token) || !token.chars().allMatch(character -> character >= '!' && character <= '~')) {
            throw invalidResponse();
        }
        log.debug("[GithubAppClient] 설치 토큰 발급 | createInstallationToken() - END | installationId: {}",
                installationId);
        return token;
    }

    public List<GithubRepositoryResDto> listRepositories(String installationToken) {
        log.debug("[GithubAppClient] 설치 저장소 목록 조회 | listRepositories() - START");
        List<Repository> repositories = collectPages(
                page -> getPage("/installation/repositories", installationToken, page, RepositoryPage.class),
                RepositoryPage::repositories);
        List<GithubRepositoryResDto> result = repositories.stream().map(this::toRepositoryResDto).toList();
        log.debug("[GithubAppClient] 설치 저장소 목록 조회 | listRepositories() - END | count: {}", result.size());
        return result;
    }

    /**
     * 연결된 GitHub 저장소에서 계정을 식별할 수 있는 Contributor ID를 모두 조회한다.
     * @param installationToken 해당 저장소에 접근할 수 있는 GitHub App 설치 토큰
     * @param fullName GitHub에서 조회한 owner/repo 형식의 저장소 이름
     * @return 양의 GitHub 계정 ID를 중복 제거한 집합
     */
    public Set<Long> listContributors(String installationToken, String fullName) {
        log.debug("[GithubAppClient] 저장소 Contributor 조회 | listContributors() - START | repository: {}", fullName);
        int separator = fullName.indexOf('/');
        String owner = fullName.substring(0, separator);
        String repository = fullName.substring(separator + 1);
        List<Contributor> contributors = collectPages(
                page -> getContributorPage(installationToken, owner, repository, page), Arrays::asList);
        Set<Long> githubIds = contributors.stream()
                .map(Contributor::id)
                .filter(GithubAppClient::isPositive)
                .collect(Collectors.toUnmodifiableSet());
        log.debug("[GithubAppClient] 저장소 Contributor 조회 | listContributors() - END | count: {}", githubIds.size());
        return githubIds;
    }

    public Optional<String> findLogin(String installationToken, long githubId) {
        log.debug("[GithubAppClient] GitHub 계정 조회 | findLogin() - START | githubId: {}", githubId);
        RequestHeadersSpec<?> request = restClient.get()
                .uri("/user/{accountId}", githubId)
                .headers(headers -> headers.setBearerAuth(installationToken));
        ResponseEntity<Account> response = exchange(request, Account.class, true);
        if (response.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
            log.debug("[GithubAppClient] GitHub 계정 조회 | findLogin() - END | githubId: {}, found: false", githubId);
            return Optional.empty();
        }

        Account account = response.getBody();
        if (!Objects.equals(account.id(), githubId) || !StringUtils.hasText(account.login())) {
            throw invalidResponse();
        }
        log.debug("[GithubAppClient] GitHub 계정 조회 | findLogin() - END | githubId: {}, found: true", githubId);
        return Optional.of(account.login());
    }

    public boolean hasRepositoryAccess(String installationToken, String fullName, String login, long githubId) {
        int separator = fullName.indexOf('/');
        RequestHeadersSpec<?> request = restClient.get()
                .uri("/repos/{owner}/{repo}/collaborators/{username}/permission",
                        fullName.substring(0, separator), fullName.substring(separator + 1), login)
                .headers(headers -> headers.setBearerAuth(installationToken));
        ResponseEntity<RepositoryPermission> response = exchange(request, RepositoryPermission.class, true);
        if (response.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
            return false;
        }

        RepositoryPermission result = response.getBody();
        if ("none".equals(result.permission())) {
            return false;
        }
        if (result.permission() == null || !READ_PERMISSIONS.contains(result.permission())
                || result.user() == null || !isPositive(result.user().id())) {
            throw invalidResponse();
        }
        return Objects.equals(result.user().id(), githubId);
    }

    private GithubRepositoryResDto toRepositoryResDto(Repository repository) {
        String fullName = repository.fullName();
        if (!isPositive(repository.id()) || !StringUtils.hasText(fullName)
                || !StringUtils.hasText(repository.htmlUrl()) || repository.privateRepository() == null) {
            throw invalidResponse();
        }

        int separator = fullName.indexOf('/');
        if (separator < 1 || separator != fullName.lastIndexOf('/') || separator == fullName.length() - 1) {
            throw invalidResponse();
        }
        return GithubRepositoryResDto.create(
                repository.id(), fullName, repository.htmlUrl(), repository.privateRepository());
    }

    private <T> ResponseEntity<T> getPage(String path, String token, int page, Class<T> bodyType) {
        RequestHeadersSpec<?> request = restClient.get()
                .uri(builder -> builder.path(path)
                        .queryParam("per_page", GITHUB_PAGE_SIZE)
                        .queryParam("page", page)
                        .build())
                .headers(headers -> headers.setBearerAuth(token));
        return exchange(request, bodyType, false);
    }

    private ResponseEntity<Contributor[]> getContributorPage(
            String installationToken, String owner, String repository, int page
    ) {
        RequestHeadersSpec<?> request = restClient.get()
                .uri(builder -> builder.path("/repos/{owner}/{repo}/contributors")
                        .queryParam("per_page", GITHUB_PAGE_SIZE)
                        .queryParam("page", page)
                        .build(owner, repository))
                .headers(headers -> headers.setBearerAuth(installationToken));
        ResponseEntity<Contributor[]> response = exchange(request, Contributor[].class, true, new Contributor[0]);
        if (response.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
            throw new CustomException(CommonErrorCode.CONFLICT);
        }
        return response;
    }

    private <B, T> List<T> collectPages(IntFunction<ResponseEntity<B>> requestPage, Function<B, List<T>> items) {
        List<T> results = new ArrayList<>();
        int page = 1;
        ResponseEntity<B> response;
        do {
            response = requestPage.apply(page);
            List<T> pageItems = items.apply(response.getBody());
            if (pageItems == null || pageItems.stream().anyMatch(Objects::isNull)) {
                throw invalidResponse();
            }
            results.addAll(pageItems);
            page++;
        } while (response.getHeaders().getOrEmpty(HttpHeaders.LINK).stream()
                .anyMatch(link -> link.contains("rel=\"next\"")));
        return results;
    }

    private <T> ResponseEntity<T> exchange(RequestHeadersSpec<?> request, Class<T> bodyType, boolean allowNotFound) {
        return exchange(request, bodyType, allowNotFound, null);
    }

    private <T> ResponseEntity<T> exchange(RequestHeadersSpec<?> request, Class<T> bodyType, boolean allowNotFound,
            T noContentBody) {
        try {
            return request.exchange((httpRequest, response) -> {
                HttpStatusCode status = response.getStatusCode();
                if (allowNotFound && status.value() == HttpStatus.NOT_FOUND.value()) {
                    return ResponseEntity.notFound().build();
                }
                if (!status.is2xxSuccessful()) {
                    log.warn("GitHub API 호출 실패 | HTTP {}", status.value());
                    throw new CustomException(GithubErrorCode.GITHUB_API_UNAVAILABLE);
                }

                T body = status.value() == HttpStatus.NO_CONTENT.value() ? noContentBody : response.bodyTo(bodyType);
                if (body == null) {
                    throw invalidResponse();
                }
                return ResponseEntity.status(status).headers(response.getHeaders()).body(body);
            });
        } catch (RestClientException exception) {
            log.warn("GitHub API 요청 또는 응답 처리 실패 | {}", exception.getClass().getSimpleName());
            throw new CustomException(GithubErrorCode.GITHUB_API_UNAVAILABLE);
        }
    }

    private static boolean isPositive(Long value) {
        return value != null && value > 0;
    }

    private CustomException invalidResponse() {
        log.warn("GitHub API 응답에 필요한 데이터가 없습니다.");
        return new CustomException(GithubErrorCode.GITHUB_API_UNAVAILABLE);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Installation(Long id, @JsonProperty("suspended_at") String suspendedAt) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record InstallationToken(String token) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record RepositoryPage(List<Repository> repositories) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Repository(
            Long id,
            @JsonProperty("full_name") String fullName,
            @JsonProperty("html_url") String htmlUrl,
            @JsonProperty("private") Boolean privateRepository
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Account(Long id, String login) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Contributor(Long id) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record RepositoryPermission(String permission, Account user) {
    }
}

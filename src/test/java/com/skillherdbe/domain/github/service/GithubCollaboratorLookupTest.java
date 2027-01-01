package com.skillherdbe.domain.github.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.skillherdbe.domain.github.client.GithubAppClient;
import com.skillherdbe.domain.github.client.GithubAppJwtProvider;
import com.skillherdbe.domain.github.exception.GithubErrorCode;
import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

class GithubCollaboratorLookupTest {

    private static final String API = "https://api.github.com";
    private static final String APP_JWT = "app-test-jwt";
    private static final String INSTALLATION_TOKEN = "installation-test-token";
    private static final String NEXT_PAGE =
            "<https://api.github.com/repos/team/renamed/collaborators?affiliation=direct&per_page=100&page=2>; rel=\"next\"";

    private MockRestServiceServer github;
    private GithubRepositoryService repositoryService;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(API);
        github = MockRestServiceServer.bindTo(builder).build();
        GithubAppJwtProvider jwtProvider = mock(GithubAppJwtProvider.class);
        given(jwtProvider.createToken()).willReturn(APP_JWT);
        repositoryService = new GithubRepositoryService(mock(MemberRepository.class), jwtProvider,
                new GithubAppClient(builder.build()));
    }

    @AfterEach
    void verifyRequests() {
        github.verify();
    }

    @Test
    @DisplayName("저장소 ID로 일치하는 설치를 찾아 현재 저장소 이름으로 직접 협업자 전 페이지를 조회한다")
    void 변경된_저장소명으로_직접_협업자_전_페이지_조회() {
        // given
        installations("[{\"id\":1},{\"id\":2},{\"id\":3}]");
        installedRepository(1, "other-installation-token", 20, "team/other");
        installedRepository(2, INSTALLATION_TOKEN, 21, "team/renamed");
        collaborators(1, withSuccess("""
                [{"id":11,"login":"first"},{"id":0},{"login":"missing-id"}]
                """, MediaType.APPLICATION_JSON).header(HttpHeaders.LINK, NEXT_PAGE));
        collaborators(2, withSuccess("[{\"id\":12},{\"id\":11}]", MediaType.APPLICATION_JSON));

        // when / then
        assertThat(repositoryService.listCollaboratorGithubIds("21")).containsExactlyInAnyOrder(11L, 12L);
    }

    @Test
    @DisplayName("직접 협업자가 없는 저장소는 빈 계정 ID 집합을 반환한다")
    void 직접_협업자가_없는_저장소_조회_성공() {
        // given
        matchingInstallation();
        collaborators(1, withSuccess("[]", MediaType.APPLICATION_JSON));

        // when / then
        assertThat(repositoryService.listCollaboratorGithubIds("21")).isEmpty();
    }

    @Test
    @DisplayName("설치에 연결된 저장소 ID가 없으면 협업자 조회가 충돌로 종료된다")
    void 연결한_저장소가_설치에_없으면_실패() {
        // given
        installations("[{\"id\":1}]");
        installedRepository(1, INSTALLATION_TOKEN, 20, "team/other");

        // when / then
        assertThatThrownBy(() -> repositoryService.listCollaboratorGithubIds("21"))
                .isInstanceOfSatisfying(CustomException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(CommonErrorCode.CONFLICT));
    }

    @Test
    @DisplayName("협업자 조회 시 GitHub가 404를 반환하면 저장소 연결 충돌로 처리한다")
    void 조회_중_저장소_연결이_해제되면_실패() {
        // given
        matchingInstallation();
        collaborators(1, withStatus(HttpStatus.NOT_FOUND));

        // when / then
        assertThatThrownBy(() -> repositoryService.listCollaboratorGithubIds("21"))
                .isInstanceOfSatisfying(CustomException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(CommonErrorCode.CONFLICT));
    }

    @Test
    @DisplayName("다음 협업자 페이지가 실패하면 전체 조회를 GitHub 오류로 처리한다")
    void 협업자_후속_페이지_실패() {
        // given
        matchingInstallation();
        collaborators(1, withSuccess("[{\"id\":11}]", MediaType.APPLICATION_JSON).header(HttpHeaders.LINK, NEXT_PAGE));
        collaborators(2, withStatus(HttpStatus.TOO_MANY_REQUESTS));

        // when / then
        assertThatThrownBy(() -> repositoryService.listCollaboratorGithubIds("21"))
                .isInstanceOfSatisfying(CustomException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(GithubErrorCode.GITHUB_API_UNAVAILABLE));
    }

    private void matchingInstallation() {
        installations("[{\"id\":2}]");
        installedRepository(2, INSTALLATION_TOKEN, 21, "team/renamed");
    }

    private void installations(String body) {
        github.expect(requestTo(API + "/app/installations?per_page=100&page=1"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + APP_JWT))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
    }

    private void installedRepository(long installationId, String token, long repositoryId, String fullName) {
        github.expect(requestTo(API + "/app/installations/" + installationId + "/access_tokens"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + APP_JWT))
                .andRespond(withSuccess("{\"token\":\"%s\"}".formatted(token), MediaType.APPLICATION_JSON));
        github.expect(requestTo(API + "/installation/repositories?per_page=100&page=1"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andRespond(withSuccess("""
                        {"repositories":[{"id":%d,"full_name":"%s","html_url":"https://github.com/%s","private":true}]}
                        """.formatted(repositoryId, fullName, fullName), MediaType.APPLICATION_JSON));
    }

    private void collaborators(int page, ResponseCreator response) {
        github.expect(requestTo(API + "/repos/team/renamed/collaborators?affiliation=direct&per_page=100&page=" + page))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + INSTALLATION_TOKEN))
                .andRespond(response);
    }
}

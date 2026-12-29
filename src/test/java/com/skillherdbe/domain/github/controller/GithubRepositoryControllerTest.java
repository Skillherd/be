package com.skillherdbe.domain.github.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillherdbe.domain.github.client.GithubAppClient;
import com.skillherdbe.domain.github.client.GithubAppJwtProvider;
import com.skillherdbe.domain.member.entity.Member;
import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.global.security.JwtProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseActions;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Import(GithubRepositoryControllerTest.GithubApiFixture.class)
class GithubRepositoryControllerTest {

    private static final String ENDPOINT = "/api/v1/github/repositories";
    private static final String GITHUB_API = "https://api.github.com";
    private static final String APP_JWT = "test-app-jwt";
    private static final long GITHUB_ID = 93L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtProvider jwtProvider;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private MockRestServiceServer github;

    @MockitoBean
    private GithubAppJwtProvider appJwtProvider;

    @AfterEach
    void verifyGithubRequests() {
        github.verify();
        github.reset();
    }

    @Test
    @DisplayName("앱과 회원 모두 접근하는 저장소를 중복 제거하고 정렬한 뒤 페이지를 적용한다")
    void 연결_가능_저장소의_두_번째_페이지_조회_성공() throws Exception {
        // given
        String skillherdJwt = issueSkillherdJwt();
        given(appJwtProvider.createToken()).willReturn(APP_JWT);
        expectGet("/app/installations?per_page=100&page=1", APP_JWT)
                .andRespond(withSuccess("""
                        [{"id":51},{"id":99,"suspended_at":"2026-12-28T00:00:00Z"}]
                        """, MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.LINK, "<https://api.github.com/app/installations?page=2>; rel=\"next\""));
        expectGet("/app/installations?per_page=100&page=2", APP_JWT)
                .andRespond(withSuccess("[{\"id\":52}]", MediaType.APPLICATION_JSON));

        expectInstallationToken(51L, "installation-one");
        expectGet("/installation/repositories?per_page=100&page=1", "installation-one")
                .andRespond(withSuccess("""
                        {"repositories":[
                          {"id":101,"full_name":"team/zebra","html_url":"https://github.com/team/zebra","private":true},
                          {"id":102,"full_name":"team/app-only","html_url":"https://github.com/team/app-only","private":true},
                          {"id":103,"full_name":"team/other-user","html_url":"https://github.com/team/other-user","private":true}
                        ]}
                        """, MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.LINK, "<https://api.github.com/installation/repositories?page=2>; rel=\"next\""));
        expectGet("/installation/repositories?per_page=100&page=2", "installation-one")
                .andRespond(withSuccess("""
                        {"repositories":[
                          {"id":104,"full_name":"team/alpha","html_url":"https://github.com/team/alpha","private":false}
                        ]}
                        """, MediaType.APPLICATION_JSON));
        expectGet("/user/93", "installation-one")
                .andRespond(withSuccess("{\"id\":93,\"login\":\"current-login\"}", MediaType.APPLICATION_JSON));
        expectGet("/repos/team/zebra/collaborators/current-login/permission", "installation-one")
                .andRespond(withSuccess("{\"permission\":\"write\",\"user\":{\"id\":93}}", MediaType.APPLICATION_JSON));
        expectGet("/repos/team/app-only/collaborators/current-login/permission", "installation-one")
                .andRespond(withResourceNotFound());
        expectGet("/repos/team/other-user/collaborators/current-login/permission", "installation-one")
                .andRespond(withSuccess("{\"permission\":\"read\",\"user\":{\"id\":94}}", MediaType.APPLICATION_JSON));
        expectGet("/repos/team/alpha/collaborators/current-login/permission", "installation-one")
                .andRespond(withSuccess("{\"permission\":\"read\",\"user\":{\"id\":93}}", MediaType.APPLICATION_JSON));

        expectInstallationToken(52L, "installation-two");
        expectGet("/installation/repositories?per_page=100&page=1", "installation-two")
                .andRespond(withSuccess("""
                        {"repositories":[
                          {"id":104,"full_name":"team/alpha","html_url":"https://github.com/team/alpha","private":false}
                        ]}
                        """, MediaType.APPLICATION_JSON));

        // when / then
        mockMvc.perform(get(ENDPOINT)
                        .param("page", "2")
                        .param("size", "1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + skillherdJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.code").value("200"))
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].repositoryId").value(101))
                .andExpect(jsonPath("$.data.content[0].fullName").value("team/zebra"))
                .andExpect(jsonPath("$.data.content[0].htmlUrl").value("https://github.com/team/zebra"))
                .andExpect(jsonPath("$.data.content[0].private").value(true))
                .andExpect(jsonPath("$.data.content[0].privateRepository").doesNotExist())
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.size").value(1))
                .andExpect(jsonPath("$.data.hasNext").value(false))
                .andExpect(result -> {
                    assertThat(result.getRequest().getSession(false)).isNull();
                    assertThat(result.getResponse().getHeader(HttpHeaders.SET_COOKIE)).isNull();
                    assertThat(result.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
                });
    }

    @Test
    @DisplayName("GitHub App 설치가 없으면 기본 페이지와 빈 목록을 반환한다")
    void 설치가_없는_저장소_목록_조회_성공() throws Exception {
        // given
        String skillherdJwt = issueSkillherdJwt();
        given(appJwtProvider.createToken()).willReturn(APP_JWT);
        expectGet("/app/installations?per_page=100&page=1", APP_JWT)
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        // when / then
        mockMvc.perform(get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, "Bearer " + skillherdJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").isEmpty())
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(20))
                .andExpect(jsonPath("$.data.hasNext").value(false));
    }

    @Test
    @DisplayName("Skillherd 토큰 없이 저장소 목록을 요청하면 401을 반환한다")
    void 저장소_목록_조회_실패_토큰_없음() throws Exception {
        // when / then
        mockMvc.perform(get(ENDPOINT))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(result ->
                        assertThat(result.getResponse().getHeader(HttpHeaders.WWW_AUTHENTICATE)).isEqualTo("Bearer"));
    }

    @ParameterizedTest
    @CsvSource({"0,20", "1,101", "abc,20"})
    @DisplayName("잘못된 페이지 값을 보내면 INVALID_REQUEST를 반환한다")
    void 저장소_목록_조회_실패_잘못된_페이지(String page, String size) throws Exception {
        // given
        String skillherdJwt = issueSkillherdJwt();

        // when / then
        mockMvc.perform(get(ENDPOINT)
                        .param("page", page)
                        .param("size", size)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + skillherdJwt))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    @DisplayName("GitHub 호출 제한은 공통 형식의 502로 처리한다")
    void 저장소_목록_조회_실패_GitHub_호출_제한() throws Exception {
        // given
        String skillherdJwt = issueSkillherdJwt();
        given(appJwtProvider.createToken()).willReturn(APP_JWT);
        expectGet("/app/installations?per_page=100&page=1", APP_JWT)
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        // when / then
        mockMvc.perform(get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, "Bearer " + skillherdJwt))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("GITHUB_API_UNAVAILABLE"))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    private String issueSkillherdJwt() {
        Member member = memberRepository.saveAndFlush(Member.builder()
                .githubId(GITHUB_ID)
                .githubLogin("previous-login")
                .build());
        return jwtProvider.createAccessToken(member.getId());
    }

    private ResponseActions expectGet(String path, String token) {
        return github.expect(requestTo(GITHUB_API + path))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private void expectInstallationToken(long installationId, String token) {
        github.expect(requestTo(GITHUB_API + "/app/installations/" + installationId + "/access_tokens"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + APP_JWT))
                .andExpect(content().json("{\"permissions\":{\"metadata\":\"read\"}}"))
                .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"token\":\"" + token + "\"}"));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class GithubApiFixture {

        private final RestClient.Builder builder = RestClient.builder().baseUrl(GITHUB_API);

        @Bean
        MockRestServiceServer fakeGithubApi() {
            return MockRestServiceServer.bindTo(builder).build();
        }

        @Bean
        @Primary
        GithubAppClient stubbedGithubAppClient(MockRestServiceServer fakeGithubApi) {
            return new GithubAppClient(builder.build());
        }
    }
}

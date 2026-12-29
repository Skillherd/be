package com.skillherdbe.domain.ranch.controller;

import static com.skillherdbe.domain.ranch.RanchTestFixtures.REPOSITORY_ID;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.REPOSITORY_NAME;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.REPOSITORY_URL;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMember;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMembership;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveRanch;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillherdbe.domain.github.client.GithubAppClient;
import com.skillherdbe.domain.github.client.GithubAppJwtProvider;
import com.skillherdbe.domain.github.dto.GithubRepositoryResDto;
import com.skillherdbe.domain.github.exception.GithubErrorCode;
import com.skillherdbe.domain.member.entity.Member;
import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.domain.ranch.repository.RanchRepository;
import com.skillherdbe.global.exception.CustomException;
import com.skillherdbe.global.security.JwtProvider;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:ranch-detail;MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RanchDetailControllerTest {

    private static final String ENDPOINT = "/api/v1/ranches/{ranchId}";
    private static final String APP_JWT = "test-app-jwt";
    private static final String INSTALLATION_TOKEN = "test-installation-token";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtProvider jwtProvider;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private RanchRepository ranchRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private GithubAppJwtProvider githubAppJwtProvider;

    @MockitoBean
    private GithubAppClient githubAppClient;

    private long ranchId;
    private long ownerId;
    private long memberId;

    @BeforeEach
    void saveRanchTeam() {
        Member owner = saveMember(memberRepository, 3101L, "ranch-owner");
        owner.updateGithubProfile("ranch-owner", "Ranch Owner", "https://example.com/owner.png", null);
        ownerId = owner.getId();
        memberId = saveMember(memberRepository, 3102L, "ranch-member").getId();
        ranchId = saveRanch(ranchRepository, "공유 프로젝트", null).getId();
        saveMembership(jdbcTemplate, ranchId, ownerId, RanchRole.OWNER);
        saveMembership(jdbcTemplate, ranchId, memberId, RanchRole.MEMBER);
    }

    @Test
    @DisplayName("Ranch 팀원은 팀원 목록과 App 연결 상태를 조회하고 미구현 필드는 null로 받는다")
    void Ranch_상세_조회_성공() throws Exception {
        // given
        given(githubAppJwtProvider.createToken()).willReturn(APP_JWT);
        given(githubAppClient.listInstallationIds(APP_JWT)).willReturn(List.of(41L));
        given(githubAppClient.createInstallationToken(APP_JWT, 41L)).willReturn(INSTALLATION_TOKEN);
        given(githubAppClient.listRepositories(INSTALLATION_TOKEN)).willReturn(List.of(GithubRepositoryResDto.create(
                REPOSITORY_ID, "example-team/renamed-project", "https://github.com/example-team/renamed-project", true)));

        // when / then
        mockMvc.perform(detailRequest(memberId, ranchId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("200"))
                .andExpect(jsonPath("$.data.ranchId").value(ranchId))
                .andExpect(jsonPath("$.data.name").value("공유 프로젝트"))
                .andExpect(jsonPath("$.data.description").value(nullValue()))
                .andExpect(jsonPath("$.data.githubRepository.fullName").value(REPOSITORY_NAME))
                .andExpect(jsonPath("$.data.githubRepository.htmlUrl").value(REPOSITORY_URL))
                .andExpect(jsonPath("$.data.githubRepository.connected").value(true))
                .andExpect(jsonPath("$.data.memberCount").value(2))
                .andExpect(jsonPath("$.data.members.length()").value(2))
                .andExpect(jsonPath("$.data.members[0].memberId").value(ownerId))
                .andExpect(jsonPath("$.data.members[0].githubLogin").value("ranch-owner"))
                .andExpect(jsonPath("$.data.members[0].name").value("Ranch Owner"))
                .andExpect(jsonPath("$.data.members[0].avatarUrl").value("https://example.com/owner.png"))
                .andExpect(jsonPath("$.data.members[0].role").value("OWNER"))
                .andExpect(jsonPath("$.data.members[1].memberId").value(memberId))
                .andExpect(jsonPath("$.data.members[1].name").value(nullValue()))
                .andExpect(jsonPath("$.data.members[1].avatarUrl").value(nullValue()))
                .andExpect(jsonPath("$.data.members[1].role").value("MEMBER"))
                .andExpect(jsonPath("$.data.sharedSkillCount").value(nullValue()))
                .andExpect(jsonPath("$.data.sharedSkillList").value(nullValue()))
                .andExpect(jsonPath("$.data.processingInspection").value(nullValue()))
                .andExpect(jsonPath("$.data.latestInspectionResult").value(nullValue()));
    }

    @Test
    @DisplayName("App이 설치된 저장소가 없으면 연결 상태를 false로 반환한다")
    void Ranch_미연결_저장소_상세_조회_성공() throws Exception {
        // given
        given(githubAppJwtProvider.createToken()).willReturn(APP_JWT);
        given(githubAppClient.listInstallationIds(APP_JWT)).willReturn(List.of());

        // when / then
        mockMvc.perform(detailRequest(ownerId, ranchId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.githubRepository.connected").value(false));
    }

    @Test
    @DisplayName("Ranch가 없거나 비팀원이 요청하면 GitHub를 조회하기 전에 404를 반환한다")
    void Ranch_상세_조회_실패_조회_범위() throws Exception {
        // given
        long outsiderId = saveMember(memberRepository, 3103L, "outsider").getId();

        // when / then
        mockMvc.perform(detailRequest(outsiderId, ranchId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(detailRequest(ownerId, Long.MAX_VALUE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        verifyNoInteractions(githubAppJwtProvider, githubAppClient);
    }

    @Test
    @DisplayName("GitHub 연결 조회 실패를 502로 처리한다")
    void Ranch_상세_조회_실패_GitHub_연동_오류() throws Exception {
        // given
        given(githubAppJwtProvider.createToken()).willReturn(APP_JWT);
        given(githubAppClient.listInstallationIds(APP_JWT))
                .willThrow(new CustomException(GithubErrorCode.GITHUB_API_UNAVAILABLE));

        // when / then
        mockMvc.perform(detailRequest(ownerId, ranchId))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("GITHUB_API_UNAVAILABLE"));
    }

    private MockHttpServletRequestBuilder detailRequest(long requesterId, long targetRanchId) {
        return get(ENDPOINT, targetRanchId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(requesterId));
    }
}

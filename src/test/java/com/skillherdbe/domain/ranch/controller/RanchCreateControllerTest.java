package com.skillherdbe.domain.ranch.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillherdbe.domain.github.dto.GithubRepositoryResDto;
import com.skillherdbe.domain.github.exception.GithubErrorCode;
import com.skillherdbe.domain.github.service.GithubRepositoryService;
import com.skillherdbe.domain.member.entity.Member;
import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.domain.ranch.entity.MemberRanch;
import com.skillherdbe.domain.ranch.entity.Ranch;
import com.skillherdbe.domain.ranch.repository.MemberRanchRepository;
import com.skillherdbe.domain.ranch.repository.RanchRepository;
import com.skillherdbe.global.exception.CustomException;
import com.skillherdbe.global.security.JwtProvider;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:ranch-create;MODE=PostgreSQL;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RanchCreateControllerTest {

    private static final String ENDPOINT = "/api/v1/ranches";
    private static final long REPOSITORY_ID = 101234L;
    private static final String REPOSITORY_NAME = "example-team/hackathon";
    private static final String REPOSITORY_URL = "https://github.com/example-team/hackathon";
    private static final String VALID_REQUEST = """
            {"name":"  해커톤 프로젝트  ","repositoryId":101234}
            """;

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

    @MockitoSpyBean
    private MemberRanchRepository memberRanchRepository;

    @MockitoBean
    private GithubRepositoryService githubRepositoryService;

    private Long memberId;

    @BeforeEach
    void saveMember() {
        memberId = memberRepository.saveAndFlush(Member.builder()
                .githubId(899L)
                .githubLogin("ranch-owner")
                .build()).getId();
    }

    @AfterEach
    void cleanCreatedRecords() {
        memberRanchRepository.deleteAllInBatch();
        ranchRepository.deleteAllInBatch();
        memberRepository.deleteAllInBatch();
    }

    @Test
    @DisplayName("Ranch와 요청자의 OWNER 멤버십을 함께 저장한다")
    void Ranch와_OWNER_멤버십_생성_성공() throws Exception {
        // given
        allowRepositoryForMember();

        // when
        ResultActions response = mockMvc.perform(createRequest(VALID_REQUEST));

        // then
        List<Ranch> ranches = ranchRepository.findAll();
        assertThat(ranches).hasSize(1);
        Ranch ranch = ranches.getFirst();
        assertThat(ranch.getName()).isEqualTo("해커톤 프로젝트");
        assertThat(ranch.getDescription()).isNull();
        assertThat(ranch.getGithubRepositoryId()).isEqualTo(Long.toString(REPOSITORY_ID));
        assertThat(ranch.getGithubRepositoryName()).isEqualTo(REPOSITORY_NAME);
        assertThat(ranch.getGithubRepositoryUrl()).isEqualTo(REPOSITORY_URL);
        assertThat(ranch.getCreatedAt()).isNotNull();
        assertThat(ranch.getUpdatedAt()).isNotNull();
        assertThat(jdbcTemplate.queryForList(
                "SELECT role FROM member_ranches WHERE ranch_id = ? AND member_id = ?",
                String.class, ranch.getId(), memberId)).containsExactly("OWNER");
        assertThat(memberRanchRepository.count()).isEqualTo(1);

        response.andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, ENDPOINT))
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.code").value("201"))
                .andExpect(jsonPath("$.data.ranchId").value(ranch.getId()))
                .andExpect(jsonPath("$.data.name").value("해커톤 프로젝트"))
                .andExpect(jsonPath("$.data.description").value(nullValue()))
                .andExpect(jsonPath("$.data.githubRepository.fullName").value(REPOSITORY_NAME))
                .andExpect(jsonPath("$.data.githubRepository.htmlUrl").value(REPOSITORY_URL))
                .andExpect(jsonPath("$.data.myRole").value("OWNER"))
                .andExpect(jsonPath("$.data.updatedAt").isString());
    }

    @Test
    @DisplayName("같은 저장소를 서로 다른 Ranch에 연결하고 각각 OWNER 멤버십을 만든다")
    void 같은_GitHub_저장소로_별도_Ranch_생성_성공() throws Exception {
        // given
        allowRepositoryForMember();

        // when
        mockMvc.perform(createRequest(VALID_REQUEST)).andExpect(status().isCreated());
        mockMvc.perform(createRequest("""
                        {"name":"다른 Ranch","description":"팀 설명","repositoryId":101234}
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.description").value("팀 설명"));

        // then
        assertThat(ranchRepository.count()).isEqualTo(2);
        assertThat(jdbcTemplate.queryForList(
                "SELECT COUNT(*) FROM member_ranches WHERE member_id = ? AND role = 'OWNER' GROUP BY ranch_id",
                Long.class, memberId)).containsExactlyInAnyOrder(1L, 1L);
    }

    @Test
    @DisplayName("OWNER 멤버십 저장 오류가 나면 앞서 삽입한 Ranch도 롤백한다")
    void Ranch_생성_실패_멤버십_저장_롤백() throws Exception {
        // given
        allowRepositoryForMember();
        doAnswer(invocation -> {
            MemberRanch membership = invocation.getArgument(0);
            assertThat(ranchRepository.existsById(membership.getRanch().getId())).isTrue();
            throw new DataIntegrityViolationException("test membership write failure");
        }).when(memberRanchRepository).saveAndFlush(any(MemberRanch.class));

        // when / then
        mockMvc.perform(createRequest(VALID_REQUEST))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
        assertThat(ranchRepository.count()).isZero();
        assertThat(memberRanchRepository.count()).isZero();
    }

    @Test
    @DisplayName("요청 저장소에 접근할 수 없으면 Ranch를 생성하지 않는다")
    void Ranch_생성_실패_저장소_접근_불가() throws Exception {
        // given
        allowRepositoryForMember();

        // when / then
        mockMvc.perform(createRequest("""
                        {"name":"접근할 수 없는 저장소","repositoryId":999}
                        """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        assertThat(ranchRepository.count()).isZero();
        assertThat(memberRanchRepository.count()).isZero();
    }

    @Test
    @DisplayName("GitHub 권한 확인이 실패하면 502를 반환하고 저장하지 않는다")
    void Ranch_생성_실패_GitHub_연동_오류() throws Exception {
        // given
        given(githubRepositoryService.findAccessibleRepositories(any(Member.class)))
                .willThrow(new CustomException(GithubErrorCode.GITHUB_API_UNAVAILABLE));

        // when / then
        mockMvc.perform(createRequest(VALID_REQUEST))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("GITHUB_API_UNAVAILABLE"));
        assertThat(ranchRepository.count()).isZero();
        assertThat(memberRanchRepository.count()).isZero();
    }

    @Test
    @DisplayName("Skillherd 토큰이 없으면 본문이 유효해도 Ranch를 생성할 수 없다")
    void Ranch_생성_실패_인증_정보_없음() throws Exception {
        // when / then
        mockMvc.perform(post(ENDPOINT).contentType(MediaType.APPLICATION_JSON).content(VALID_REQUEST))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        assertThat(ranchRepository.count()).isZero();
    }

    @ParameterizedTest
    @MethodSource("invalidRequests")
    @DisplayName("입력의 이름과 GitHub 저장소 ID를 검증한다")
    void Ranch_생성_실패_요청_형식_오류(String request) throws Exception {
        // when / then
        mockMvc.perform(createRequest(request))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        assertThat(ranchRepository.count()).isZero();
        assertThat(memberRanchRepository.count()).isZero();
    }

    private static Stream<String> invalidRequests() {
        return Stream.of(
                "{\"name\":\"   \",\"repositoryId\":101234}",
                "{\"name\":\"" + "가".repeat(101) + "\",\"repositoryId\":101234}",
                "{\"name\":\"Ranch\"}",
                "{\"name\":\"Ranch\",\"repositoryId\":0}",
                "{\"name\":\"Ranch\",\"repositoryId\":101234.5}",
                "{\"name\":\"Ranch\",\"repositoryId\":\"101234\"}",
                "{\"name\":\"Ranch\",\"repositoryId\":9223372036854775808}");
    }

    private void allowRepositoryForMember() {
        given(githubRepositoryService.findAccessibleRepositories(
                argThat(member -> member != null && memberId.equals(member.getId()))))
                .willReturn(List.of(GithubRepositoryResDto.create(REPOSITORY_ID, REPOSITORY_NAME, REPOSITORY_URL, true)));
    }

    private MockHttpServletRequestBuilder createRequest(String body) {
        return post(ENDPOINT)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(memberId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }
}

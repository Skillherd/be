package com.skillherdbe.domain.ranch.controller;

import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMember;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMembership;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveRanch;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillherdbe.domain.member.entity.Member;
import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.domain.ranch.repository.RanchRepository;
import com.skillherdbe.global.security.JwtProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RanchMembersControllerTest {

    private static final String ENDPOINT = "/api/v1/ranches/{ranchId}/members";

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

    private long ranchId;
    private long ownerId;
    private long memberId;

    @BeforeEach
    void saveRanchTeam() {
        memberId = saveMember(memberRepository, 4101L, "ranch-member").getId();
        Member owner = saveMember(memberRepository, 4102L, "ranch-owner");
        owner.updateGithubProfile("ranch-owner", "Ranch Owner", "https://example.com/owner.png", null);
        ownerId = owner.getId();
        ranchId = saveRanch(ranchRepository, "팀원 목록 Ranch", null).getId();
        saveMembership(jdbcTemplate, ranchId, ownerId, RanchRole.OWNER);
        saveMembership(jdbcTemplate, ranchId, memberId, RanchRole.MEMBER);
    }

    @Test
    @DisplayName("Ranch 팀원은 멤버십 순서대로 프로필과 역할을 조회한다")
    void Ranch_팀원_목록_조회_성공() throws Exception {
        mockMvc.perform(membersRequest(memberId, ranchId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.members.length()").value(2))
                .andExpect(jsonPath("$.data.members[0].memberId").value(ownerId))
                .andExpect(jsonPath("$.data.members[0].githubLogin").value("ranch-owner"))
                .andExpect(jsonPath("$.data.members[0].name").value("Ranch Owner"))
                .andExpect(jsonPath("$.data.members[0].avatarUrl").value("https://example.com/owner.png"))
                .andExpect(jsonPath("$.data.members[0].role").value("OWNER"))
                .andExpect(jsonPath("$.data.members[1].memberId").value(memberId))
                .andExpect(jsonPath("$.data.members[1].githubLogin").value("ranch-member"))
                .andExpect(jsonPath("$.data.members[1].name").value(nullValue()))
                .andExpect(jsonPath("$.data.members[1].avatarUrl").value(nullValue()))
                .andExpect(jsonPath("$.data.members[1].role").value("MEMBER"))
                .andExpect(jsonPath("$.data.memberCount").doesNotExist());
    }

    @Test
    @DisplayName("비팀원과 존재하지 않는 Ranch는 404를 받는다")
    void Ranch_팀원_목록_조회_실패_Ranch_접근_범위() throws Exception {
        long outsiderId = saveMember(memberRepository, 4103L, "outsider").getId();

        mockMvc.perform(membersRequest(outsiderId, ranchId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(membersRequest(ownerId, Long.MAX_VALUE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("토큰이 없으면 팀원 목록 조회는 401을 반환한다")
    void Ranch_팀원_목록_조회_실패_토큰_누락() throws Exception {
        mockMvc.perform(get(ENDPOINT, ranchId))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "not-a-number"})
    @DisplayName("팀원 목록 조회의 Ranch ID는 양의 정수여야 한다")
    void Ranch_팀원_목록_조회_실패_Ranch_ID(String invalidRanchId) throws Exception {
        mockMvc.perform(get(ENDPOINT, invalidRanchId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(ownerId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    private MockHttpServletRequestBuilder membersRequest(long requesterId, long targetRanchId) {
        return get(ENDPOINT, targetRanchId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(requesterId));
    }
}

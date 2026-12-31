package com.skillherdbe.domain.ranchinvitation.controller;

import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMember;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMembership;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveRanch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RanchInviteCandidateControllerTest {

    private static final String ENDPOINT = "/api/v1/ranches/{ranchId}/invite-candidates";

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
        ownerId = saveMember(memberRepository, 4501L, "herd-owner").getId();
        memberId = saveMember(memberRepository, 4502L, "herd-member").getId();
        ranchId = saveRanch(ranchRepository, "초대 후보 Ranch", null).getId();
        saveMembership(jdbcTemplate, ranchId, ownerId, RanchRole.OWNER);
        saveMembership(jdbcTemplate, ranchId, memberId, RanchRole.MEMBER);
    }

    @Test
    @DisplayName("GitHub 사용자명 중간에 검색어가 있어도 후보에 포함하고 사용자명 순으로 반환한다")
    void 초대_후보_사용자명_부분_일치_성공() throws Exception {
        // given
        Member suffixMatch = saveMember(memberRepository, 4503L, "team-member");
        Member prefixMatch = saveMember(memberRepository, 4504L, "member-team");
        memberRepository.saveAndFlush(Member.builder()
                .githubId(4505L)
                .githubLogin("other-user")
                .name("Member Example")
                .build());

        // when
        ResultActions result = mockMvc.perform(searchRequest(ownerId, ranchId, "member"));

        // then
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.code").value("200"))
                .andExpect(jsonPath("$.data.candidates.length()").value(2))
                .andExpect(jsonPath("$.data.candidates[0].memberId").value(prefixMatch.getId()))
                .andExpect(jsonPath("$.data.candidates[0].githubLogin").value("member-team"))
                .andExpect(jsonPath("$.data.candidates[1].memberId").value(suffixMatch.getId()))
                .andExpect(jsonPath("$.data.candidates[1].githubLogin").value("team-member"));
    }

    @Test
    @DisplayName("검색어의 앞뒤 공백과 GitHub 사용자명의 대소문자를 무시한다")
    void 초대_후보_검색어_정규화_성공() throws Exception {
        // given
        Member candidate = saveMember(memberRepository, 4503L, "Team-Member");

        // when
        ResultActions result = mockMvc.perform(searchRequest(ownerId, ranchId, "  MeMbEr  "));

        // then
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.data.candidates.length()").value(1))
                .andExpect(jsonPath("$.data.candidates[0].memberId").value(candidate.getId()))
                .andExpect(jsonPath("$.data.candidates[0].githubLogin").value("Team-Member"));
    }

    @Test
    @DisplayName("대상 Ranch의 OWNER와 MEMBER를 제외하고 다른 Ranch의 팀원은 포함한다")
    void 초대_후보_대상_Ranch_팀원_제외_성공() throws Exception {
        // given
        Member candidate = saveMember(memberRepository, 4503L, "herd-other-team");
        long otherRanchId = saveRanch(ranchRepository, "다른 Ranch", null).getId();
        saveMembership(jdbcTemplate, otherRanchId, candidate.getId(), RanchRole.OWNER);

        // when
        ResultActions result = mockMvc.perform(searchRequest(ownerId, ranchId, "herd"));

        // then
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.data.candidates.length()").value(1))
                .andExpect(jsonPath("$.data.candidates[0].memberId").value(candidate.getId()));
    }

    @Test
    @DisplayName("공개 프로필을 반환하고 미설정된 이름, 아바타, 공개 이메일은 null로 반환한다")
    void 초대_후보_공개_프로필_직렬화_성공() throws Exception {
        // given
        Member emptyProfile = saveMember(memberRepository, 4503L, "profile-empty");
        Member publicProfile = memberRepository.saveAndFlush(Member.builder()
                .githubId(4504L)
                .githubLogin("profile-public")
                .name("Team Member")
                .avatarUrl("https://example.com/avatar.png")
                .email("candidate@example.com")
                .build());

        // when
        ResultActions result = mockMvc.perform(searchRequest(ownerId, ranchId, "profile"));

        // then
        result.andExpect(status().isOk())
                .andExpect(content().json("""
                        {
                          "status": "SUCCESS",
                          "code": "200",
                          "message": "요청을 처리했습니다.",
                          "data": {
                            "candidates": [
                              {
                                "memberId": %d,
                                "githubLogin": "profile-empty",
                                "name": null,
                                "avatarUrl": null,
                                "publicEmail": null
                              },
                              {
                                "memberId": %d,
                                "githubLogin": "profile-public",
                                "name": "Team Member",
                                "avatarUrl": "https://example.com/avatar.png",
                                "publicEmail": "candidate@example.com"
                              }
                            ]
                          }
                        }
                        """.formatted(emptyProfile.getId(), publicProfile.getId()), JsonCompareMode.STRICT));
    }

    @Test
    @DisplayName("일치하는 회원이 없으면 후보를 빈 배열로 반환한다")
    void 초대_후보_검색_결과_없음_성공() throws Exception {
        // given
        saveMember(memberRepository, 4503L, "team-member");

        // when
        ResultActions result = mockMvc.perform(searchRequest(ownerId, ranchId, "unmatched"));

        // then
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.data.candidates").isArray())
                .andExpect(jsonPath("$.data.candidates.length()").value(0));
    }

    @ParameterizedTest
    @ValueSource(strings = {"%", "_"})
    @DisplayName("검색어의 특수문자는 문자 그대로 비교한다")
    void 초대_후보_특수문자_검색_성공(String githubLogin) throws Exception {
        // given
        saveMember(memberRepository, 4503L, "team-member");

        // when
        ResultActions result = mockMvc.perform(searchRequest(ownerId, ranchId, githubLogin));

        // then
        result.andExpect(status().isOk())
                .andExpect(jsonPath("$.data.candidates.length()").value(0));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    @DisplayName("githubLogin을 누락하거나 빈 값 또는 공백으로 전달하면 400을 반환한다")
    void 초대_후보_검색_실패_필수_검색어(String githubLogin) throws Exception {
        // given
        MockHttpServletRequestBuilder request = authenticatedRequest(ownerId, Long.toString(ranchId));
        if (githubLogin != null) {
            request.param("githubLogin", githubLogin);
        }

        // when
        ResultActions result = mockMvc.perform(request);

        // then
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"name", "email"})
    @DisplayName("githubLogin 대신 이전 명세의 파라미터만 전달하면 400을 반환한다")
    void 초대_후보_검색_실패_쿼리_파라미터(String parameterName) throws Exception {
        // given
        MockHttpServletRequestBuilder request = authenticatedRequest(ownerId, Long.toString(ranchId))
                .param(parameterName, "member");

        // when
        ResultActions result = mockMvc.perform(request);

        // then
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "not-a-number"})
    @DisplayName("Ranch ID가 양의 정수가 아니면 400을 반환한다")
    void 초대_후보_검색_실패_Ranch_ID(String invalidRanchId) throws Exception {
        // given
        MockHttpServletRequestBuilder request = authenticatedRequest(ownerId, invalidRanchId)
                .param("githubLogin", "member");

        // when
        ResultActions result = mockMvc.perform(request);

        // then
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    @DisplayName("대상 Ranch의 MEMBER가 검색하면 403을 반환한다")
    void 초대_후보_검색_실패_MEMBER_권한() throws Exception {
        // given
        saveMember(memberRepository, 4503L, "team-member");

        // when
        ResultActions result = mockMvc.perform(searchRequest(memberId, ranchId, "member"));

        // then
        result.andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.data").doesNotHaveJsonPath());
    }

    @Test
    @DisplayName("다른 Ranch의 OWNER가 자신이 참여하지 않은 Ranch에서 검색하면 404를 반환한다")
    void 초대_후보_검색_실패_대상_Ranch_비참여() throws Exception {
        // given
        Member outsider = saveMember(memberRepository, 4503L, "outsider");
        long otherRanchId = saveRanch(ranchRepository, "다른 Ranch", null).getId();
        saveMembership(jdbcTemplate, otherRanchId, outsider.getId(), RanchRole.OWNER);

        // when
        ResultActions result = mockMvc.perform(searchRequest(outsider.getId(), ranchId, "member"));

        // then
        result.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("존재하지 않는 Ranch에서 검색하면 404를 반환한다")
    void 초대_후보_검색_실패_Ranch_없음() throws Exception {
        // given
        MockHttpServletRequestBuilder request = searchRequest(ownerId, Long.MAX_VALUE, "member");

        // when
        ResultActions result = mockMvc.perform(request);

        // then
        result.andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("Bearer 토큰을 누락하면 401과 인증 헤더를 반환한다")
    void 초대_후보_검색_실패_토큰_누락() throws Exception {
        // given
        MockHttpServletRequestBuilder request = get(ENDPOINT, ranchId).param("githubLogin", "member");

        // when
        ResultActions result = mockMvc.perform(request);

        // then
        result.andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    private MockHttpServletRequestBuilder searchRequest(long requesterId, long targetRanchId, String githubLogin) {
        return authenticatedRequest(requesterId, Long.toString(targetRanchId)).param("githubLogin", githubLogin);
    }

    private MockHttpServletRequestBuilder authenticatedRequest(long requesterId, String targetRanchId) {
        return get(ENDPOINT, targetRanchId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(requesterId));
    }
}

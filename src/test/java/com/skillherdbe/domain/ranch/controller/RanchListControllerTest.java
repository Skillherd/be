package com.skillherdbe.domain.ranch.controller;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillherdbe.domain.member.entity.Member;
import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.domain.ranch.entity.Ranch;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.domain.ranch.repository.RanchRepository;
import com.skillherdbe.global.security.JwtProvider;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
class RanchListControllerTest {

    private static final String ENDPOINT = "/api/v1/ranches";
    private static final String REPOSITORY_NAME = "example-team/hackathon";
    private static final String REPOSITORY_URL = "https://github.com/example-team/hackathon";
    private static final OffsetDateTime UPDATED_AT = OffsetDateTime.parse("2026-12-26T18:00:00+09:00");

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

    @Test
    @DisplayName("조회 회원의 역할과 Ranch만 반환하고 수정 시각과 ID 순서에 따라 커서로 이동한다")
    void Ranch_목록_커서_조회_성공() throws Exception {
        // given
        long memberId = saveMember(2101L, "ranch-list-member");
        long otherMemberId = saveMember(2102L, "other-ranch-member");
        long ownedRanchId = saveRanch("내가 생성한 Ranch", null, UPDATED_AT);
        long joinedRanchId = saveRanch("초대를 수락한 Ranch", "공유 프로젝트", UPDATED_AT);
        long olderRanchId = saveRanch("이전에 수정한 Ranch", null, UPDATED_AT.minusDays(1));
        long otherRanchId = saveRanch("다른 회원의 Ranch", null, UPDATED_AT.plusDays(1));
        saveMembership(ownedRanchId, memberId, RanchRole.OWNER);
        saveMembership(joinedRanchId, memberId, RanchRole.MEMBER);
        saveMembership(joinedRanchId, otherMemberId, RanchRole.OWNER);
        saveMembership(olderRanchId, memberId, RanchRole.OWNER);
        saveMembership(otherRanchId, otherMemberId, RanchRole.OWNER);

        // when / then
        mockMvc.perform(listRequest(memberId).param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.code").value("200"))
                .andExpect(jsonPath("$.data.content.length()").value(2))
                .andExpect(jsonPath("$.data.content[0].ranchId").value(joinedRanchId))
                .andExpect(jsonPath("$.data.content[0].name").value("초대를 수락한 Ranch"))
                .andExpect(jsonPath("$.data.content[0].description").value("공유 프로젝트"))
                .andExpect(jsonPath("$.data.content[0].myRole").value("MEMBER"))
                .andExpect(jsonPath("$.data.content[0].githubRepository.fullName").value(REPOSITORY_NAME))
                .andExpect(jsonPath("$.data.content[0].githubRepository.htmlUrl").value(REPOSITORY_URL))
                .andExpect(jsonPath("$.data.content[0].updatedAt").value("2026-12-26T09:00:00Z"))
                .andExpect(jsonPath("$.data.content[1].ranchId").value(ownedRanchId))
                .andExpect(jsonPath("$.data.content[1].description").value(nullValue()))
                .andExpect(jsonPath("$.data.content[1].myRole").value("OWNER"))
                .andExpect(jsonPath("$.data.size").value(2))
                .andExpect(jsonPath("$.data.totalCount").value(3))
                .andExpect(jsonPath("$.data.hasNext").value(true))
                .andExpect(jsonPath("$.data.nextCursor").value("2"));

        mockMvc.perform(listRequest(memberId).param("cursor", "2").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].ranchId").value(olderRanchId))
                .andExpect(jsonPath("$.data.totalCount").value(3))
                .andExpect(jsonPath("$.data.hasNext").value(false))
                .andExpect(jsonPath("$.data.nextCursor").value(nullValue()));
    }

    @Test
    @DisplayName("참여 중인 Ranch가 없는 회원은 기본 크기의 빈 목록을 받는다")
    void Ranch_빈_목록_조회_성공() throws Exception {
        // given
        long memberId = saveMember(2101L, "ranch-list-member");

        // when / then
        mockMvc.perform(listRequest(memberId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").isEmpty())
                .andExpect(jsonPath("$.data.size").value(20))
                .andExpect(jsonPath("$.data.totalCount").value(0))
                .andExpect(jsonPath("$.data.hasNext").value(false))
                .andExpect(jsonPath("$.data.nextCursor").value(nullValue()));
    }

    @Test
    @DisplayName("목록 범위를 넘긴 유효한 커서는 빈 목록과 전체 건수를 반환한다")
    void Ranch_범위를_넘긴_커서_조회_성공() throws Exception {
        // given
        long memberId = saveMember(2101L, "ranch-list-member");
        long ranchId = saveRanch("내가 생성한 Ranch", null, UPDATED_AT);
        saveMembership(ranchId, memberId, RanchRole.OWNER);

        // when / then
        mockMvc.perform(listRequest(memberId).param("cursor", Long.toString(Long.MAX_VALUE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").isEmpty())
                .andExpect(jsonPath("$.data.totalCount").value(1))
                .andExpect(jsonPath("$.data.hasNext").value(false))
                .andExpect(jsonPath("$.data.nextCursor").value(nullValue()));
    }

    @ParameterizedTest
    @CsvSource({"cursor,''", "cursor,-1", "cursor,1.5", "cursor,9223372036854775808", "size,0", "size,101", "size,abc"})
    @DisplayName("잘못된 조회 커서 또는 크기를 400으로 처리한다")
    void Ranch_목록_조회_실패_잘못된_파라미터(String parameter, String value) throws Exception {
        // given
        long memberId = saveMember(2101L, "ranch-list-member");

        // when / then
        mockMvc.perform(listRequest(memberId).param(parameter, value))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    @DisplayName("Skillherd 토큰이 없는 요청은 401로 처리한다")
    void Ranch_목록_조회_실패_인증_정보_없음() throws Exception {
        // when / then
        mockMvc.perform(get(ENDPOINT))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    private long saveMember(long githubId, String githubLogin) {
        return memberRepository.saveAndFlush(Member.builder()
                .githubId(githubId)
                .githubLogin(githubLogin)
                .build()).getId();
    }

    private long saveRanch(String name, String description, OffsetDateTime updatedAt) {
        Ranch ranch = ranchRepository.saveAndFlush(Ranch.builder()
                .name(name)
                .description(description)
                .githubRepositoryName(REPOSITORY_NAME)
                .githubRepositoryId("101234")
                .githubRepositoryUrl(REPOSITORY_URL)
                .build());
        jdbcTemplate.update("UPDATE ranches SET updated_at = ? WHERE ranch_id = ?", updatedAt, ranch.getId());
        return ranch.getId();
    }

    private void saveMembership(long ranchId, long memberId, RanchRole role) {
        jdbcTemplate.update("INSERT INTO member_ranches (ranch_id, member_id, role) VALUES (?, ?, ?)",
                ranchId, memberId, role.name());
    }

    private MockHttpServletRequestBuilder listRequest(long memberId) {
        return get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(memberId));
    }
}

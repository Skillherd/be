package com.skillherdbe.domain.ranch.controller;

import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMember;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMembership;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveRanch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.domain.ranch.repository.MemberRanchRepository;
import com.skillherdbe.domain.ranch.repository.RanchRepository;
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
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RanchMemberWriteControllerTest {

    private static final String MEMBERS_PATH = "/api/v1/ranches/{ranchId}/members";
    private static final String MEMBER_PATH = MEMBERS_PATH + "/{memberId}";
    private static final String OWNER_REQUEST = "{\"role\":\"OWNER\"}";
    private static final String MEMBER_REQUEST = "{\"role\":\"MEMBER\"}";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtProvider jwtProvider;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private RanchRepository ranchRepository;

    @Autowired
    private MemberRanchRepository memberRanchRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long ranchId;
    private long ownerId;
    private long memberId;
    private long outsiderId;
    private Long otherRanchId;

    @BeforeEach
    void saveRanchTeam() {
        ownerId = saveMember(memberRepository, 4201L, "ranch-owner").getId();
        memberId = saveMember(memberRepository, 4202L, "ranch-member").getId();
        outsiderId = saveMember(memberRepository, 4203L, "outsider").getId();
        ranchId = saveRanch(ranchRepository, "팀원 관리 Ranch", null).getId();
        saveMembership(jdbcTemplate, ranchId, ownerId, RanchRole.OWNER);
        saveMembership(jdbcTemplate, ranchId, memberId, RanchRole.MEMBER);
    }

    @AfterEach
    void cleanFixtures() {
        jdbcTemplate.update("DELETE FROM member_ranches WHERE ranch_id = ?", ranchId);
        ranchRepository.deleteById(ranchId);
        if (otherRanchId != null) {
            jdbcTemplate.update("DELETE FROM member_ranches WHERE ranch_id = ?", otherRanchId);
            ranchRepository.deleteById(otherRanchId);
        }
        memberRepository.deleteAllByIdInBatch(List.of(ownerId, memberId, outsiderId));
    }

    @Test
    @DisplayName("유일한 OWNER도 MEMBER를 제외할 수 있고 제외된 회원의 Ranch 접근은 해제된다")
    void Ranch_팀원_제외_성공() throws Exception {
        mockMvc.perform(removeRequest(ownerId, ranchId, memberId))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        assertThat(memberRanchRepository.findByRanchIdAndMemberId(ranchId, memberId)).isEmpty();
        assertThat(memberRepository.existsById(memberId)).isTrue();
        assertThat(ranchRepository.existsById(ranchId)).isTrue();
        assertThat(memberRanchRepository.countByRanchIdAndRole(ranchId, RanchRole.OWNER)).isEqualTo(1);
        mockMvc.perform(get(MEMBERS_PATH, ranchId).header(HttpHeaders.AUTHORIZATION, bearer(memberId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("마지막 OWNER를 제외하거나 MEMBER로 강등하려는 요청은 409를 반환한다")
    void Ranch_마지막_OWNER_제외와_강등_실패() throws Exception {
        mockMvc.perform(removeRequest(ownerId, ranchId, ownerId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
        mockMvc.perform(roleRequest(ownerId, ranchId, ownerId).content(MEMBER_REQUEST))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        assertThat(memberRanchRepository.findRoleByRanchIdAndMemberId(ranchId, ownerId)).contains(RanchRole.OWNER);
        assertThat(memberRanchRepository.countByRanchIdAndRole(ranchId, RanchRole.OWNER)).isEqualTo(1);
    }

    @Test
    @DisplayName("마지막 OWNER가 같은 역할을 요청하면 현재 값을 반환한다")
    void Ranch_같은_역할_요청_성공() throws Exception {
        mockMvc.perform(roleRequest(ownerId, ranchId, ownerId).content(OWNER_REQUEST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ranchId").value(ranchId))
                .andExpect(jsonPath("$.data.memberId").value(ownerId))
                .andExpect(jsonPath("$.data.role").value("OWNER"));

        assertThat(memberRanchRepository.countByRanchIdAndRole(ranchId, RanchRole.OWNER)).isEqualTo(1);
    }

    @Test
    @DisplayName("MEMBER를 OWNER로 승격하면 기존 OWNER를 MEMBER로 강등할 수 있다")
    void Ranch_팀원_권한_변경_성공() throws Exception {
        mockMvc.perform(roleRequest(ownerId, ranchId, memberId).content(OWNER_REQUEST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ranchId").value(ranchId))
                .andExpect(jsonPath("$.data.memberId").value(memberId))
                .andExpect(jsonPath("$.data.role").value("OWNER"));
        mockMvc.perform(roleRequest(ownerId, ranchId, ownerId).content(MEMBER_REQUEST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.memberId").value(ownerId))
                .andExpect(jsonPath("$.data.role").value("MEMBER"));

        assertThat(memberRanchRepository.findRoleByRanchIdAndMemberId(ranchId, memberId)).contains(RanchRole.OWNER);
        assertThat(memberRanchRepository.findRoleByRanchIdAndMemberId(ranchId, ownerId)).contains(RanchRole.MEMBER);
        mockMvc.perform(removeRequest(ownerId, ranchId, memberId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("MEMBER는 403을 받고 비팀원은 Ranch 팀원 관리 시 404를 받는다")
    void Ranch_팀원_관리_실패_요청자_권한() throws Exception {
        mockMvc.perform(removeRequest(memberId, ranchId, ownerId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(roleRequest(memberId, ranchId, ownerId).content(MEMBER_REQUEST))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(removeRequest(outsiderId, ranchId, memberId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(roleRequest(outsiderId, ranchId, memberId).content(OWNER_REQUEST))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("다른 Ranch에만 속한 팀원을 제외하거나 권한을 바꿀 수 없다")
    void Ranch_팀원_관리_실패_대상_Ranch_범위() throws Exception {
        otherRanchId = saveRanch(ranchRepository, "다른 Ranch", null).getId();
        saveMembership(jdbcTemplate, otherRanchId, ownerId, RanchRole.OWNER);
        saveMembership(jdbcTemplate, otherRanchId, outsiderId, RanchRole.MEMBER);

        mockMvc.perform(removeRequest(ownerId, ranchId, outsiderId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(roleRequest(ownerId, ranchId, outsiderId).content(OWNER_REQUEST))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        assertThat(memberRanchRepository.findRoleByRanchIdAndMemberId(otherRanchId, outsiderId))
                .contains(RanchRole.MEMBER);
    }

    @ParameterizedTest
    @MethodSource("invalidRoleRequests")
    @DisplayName("정상적인 역할 문자열이 없는 요청은 400으로 처리한다")
    void Ranch_팀원_권한_변경_실패_역할_검증(String body) throws Exception {
        mockMvc.perform(roleRequest(ownerId, ranchId, memberId).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    @DisplayName("Ranch ID와 대상 회원 ID는 양의 정수여야 한다")
    void Ranch_팀원_관리_실패_경로_변수_검증() throws Exception {
        mockMvc.perform(removeRequest(ownerId, 0, memberId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mockMvc.perform(roleRequest(ownerId, ranchId, -1).content(OWNER_REQUEST))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    private static Stream<String> invalidRoleRequests() {
        return Stream.of("{}", "{\"role\":null}", "{\"role\":0}", "{\"role\":\"ADMIN\"}", "{\"role\":\"member\"}");
    }

    private MockHttpServletRequestBuilder removeRequest(long requesterId, long targetRanchId, long targetMemberId) {
        return delete(MEMBER_PATH, targetRanchId, targetMemberId).header(HttpHeaders.AUTHORIZATION, bearer(requesterId));
    }

    private MockHttpServletRequestBuilder roleRequest(long requesterId, long targetRanchId, long targetMemberId) {
        return patch(MEMBER_PATH, targetRanchId, targetMemberId)
                .header(HttpHeaders.AUTHORIZATION, bearer(requesterId))
                .contentType(MediaType.APPLICATION_JSON);
    }

    private String bearer(long requesterId) {
        return "Bearer " + jwtProvider.createAccessToken(requesterId);
    }
}

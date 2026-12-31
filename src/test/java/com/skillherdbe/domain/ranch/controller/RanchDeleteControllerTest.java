package com.skillherdbe.domain.ranch.controller;

import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMember;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMembership;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveRanch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.domain.ranch.repository.RanchRepository;
import com.skillherdbe.global.security.JwtProvider;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RanchDeleteControllerTest {

    private static final String ROOT = "/api/v1/ranches";
    private static final String ENDPOINT = ROOT + "/{ranchId}";
    private static final OffsetDateTime INVITED_AT = OffsetDateTime.parse("2026-12-26T09:00:00Z");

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

    private final List<Long> ranchIds = new ArrayList<>();
    private final List<Long> memberIds = new ArrayList<>();
    private long ownerId;
    private long ranchId;
    private long invitationTargetId;

    @BeforeEach
    void saveRanchWithInvitation() {
        ownerId = createMember(3301L, "ranch-owner");
        invitationTargetId = createMember(3304L, "invitation-target");
        ranchId = createOwnedRanch("삭제할 Ranch");
        saveInvitation(ranchId, invitationTargetId, false);
    }

    @AfterEach
    void cleanFixtures() {
        jdbcTemplate.execute("DROP TABLE IF EXISTS ranch_delete_controller_test_dependency");
        for (Long savedRanchId : ranchIds) {
            jdbcTemplate.update("DELETE FROM ranch_invitations WHERE ranch_id = ?", savedRanchId);
            jdbcTemplate.update("DELETE FROM member_ranches WHERE ranch_id = ?", savedRanchId);
            ranchRepository.deleteById(savedRanchId);
        }
        memberRepository.deleteAllByIdInBatch(memberIds);
    }

    @Test
    @DisplayName("OWNER가 Ranch를 삭제하면 연결된 초대와 멤버십도 함께 삭제한다")
    void Ranch_삭제_성공() throws Exception {
        // given
        long memberId = createMember(3302L, "ranch-member");
        saveMembership(jdbcTemplate, ranchId, memberId, RanchRole.MEMBER);
        saveInvitation(ranchId, memberId, true);
        long otherRanchId = createOwnedRanch("남겨 둘 Ranch");
        saveInvitation(otherRanchId, invitationTargetId, false);

        // when
        mockMvc.perform(deleteRequest(ownerId, ranchId))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        // then
        assertThat(ranchRepository.existsById(ranchId)).isFalse();
        assertThat(invitationCount(ranchId)).isZero();
        assertThat(membershipCount(ranchId)).isZero();
        assertThat(invitationCount(otherRanchId)).isEqualTo(1);
        assertThat(membershipCount(otherRanchId)).isEqualTo(1);
        mockMvc.perform(get(ENDPOINT, ranchId).header(HttpHeaders.AUTHORIZATION, bearer(ownerId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(get(ROOT).header(HttpHeaders.AUTHORIZATION, bearer(ownerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalCount").value(1))
                .andExpect(jsonPath("$.data.content[0].ranchId").value(otherRanchId));
    }

    @Test
    @DisplayName("Ranch 삭제가 FK 충돌로 실패하면 초대와 멤버십 삭제도 롤백한다")
    void Ranch_삭제_실패_연관_데이터_롤백() throws Exception {
        // given
        jdbcTemplate.execute("""
                CREATE TABLE ranch_delete_controller_test_dependency (
                    ranch_id BIGINT PRIMARY KEY REFERENCES ranches (ranch_id)
                )
                """);
        jdbcTemplate.update("INSERT INTO ranch_delete_controller_test_dependency (ranch_id) VALUES (?)", ranchId);

        // when
        mockMvc.perform(deleteRequest(ownerId, ranchId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        // then
        assertThat(ranchRepository.existsById(ranchId)).isTrue();
        assertThat(invitationCount(ranchId)).isEqualTo(1);
        assertThat(membershipCount(ranchId)).isEqualTo(1);
    }

    @Test
    @DisplayName("MEMBER는 403을 받고 비팀원과 없는 Ranch는 404를 받는다")
    void Ranch_삭제_실패_권한과_대상() throws Exception {
        // given
        long memberId = createMember(3302L, "ranch-member");
        long outsiderId = createMember(3303L, "outsider");
        saveMembership(jdbcTemplate, ranchId, memberId, RanchRole.MEMBER);

        // when / then
        mockMvc.perform(deleteRequest(memberId, ranchId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(deleteRequest(outsiderId, ranchId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(deleteRequest(ownerId, Long.MAX_VALUE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        assertThat(ranchRepository.existsById(ranchId)).isTrue();
        assertThat(invitationCount(ranchId)).isEqualTo(1);
        assertThat(membershipCount(ranchId)).isEqualTo(2);
    }

    private long createMember(long githubId, String login) {
        long id = saveMember(memberRepository, githubId, login).getId();
        memberIds.add(id);
        return id;
    }

    private long createOwnedRanch(String name) {
        long id = saveRanch(ranchRepository, name, null).getId();
        ranchIds.add(id);
        saveMembership(jdbcTemplate, id, ownerId, RanchRole.OWNER);
        return id;
    }

    private void saveInvitation(long targetRanchId, long targetMemberId, boolean accepted) {
        jdbcTemplate.update("""
                INSERT INTO ranch_invitations (ranch_id, invited_by_member_id, target_member_id, role,
                                               created_at, expires_at, is_watched, is_accepted, accepted_at)
                VALUES (?, ?, ?, 'MEMBER', ?, ?, FALSE, ?, ?)
                """, targetRanchId, ownerId, targetMemberId, INVITED_AT, INVITED_AT.plusHours(24),
                accepted, accepted ? INVITED_AT.plusMinutes(1) : null);
    }

    private long invitationCount(long targetRanchId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM ranch_invitations WHERE ranch_id = ?",
                Long.class, targetRanchId);
    }

    private long membershipCount(long targetRanchId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM member_ranches WHERE ranch_id = ?",
                Long.class, targetRanchId);
    }

    private MockHttpServletRequestBuilder deleteRequest(long requesterId, long targetRanchId) {
        return delete(ENDPOINT, targetRanchId).header(HttpHeaders.AUTHORIZATION, bearer(requesterId));
    }

    private String bearer(long memberId) {
        return "Bearer " + jwtProvider.createAccessToken(memberId);
    }
}

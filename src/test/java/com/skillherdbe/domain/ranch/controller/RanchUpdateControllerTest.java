package com.skillherdbe.domain.ranch.controller;

import static com.skillherdbe.domain.ranch.RanchTestFixtures.REPOSITORY_NAME;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.REPOSITORY_URL;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMember;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMembership;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveRanch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.domain.ranch.entity.Ranch;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.domain.ranch.repository.RanchRepository;
import com.skillherdbe.global.security.JwtProvider;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.stream.Stream;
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
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RanchUpdateControllerTest {

    private static final String ENDPOINT = "/api/v1/ranches/{ranchId}";
    private static final String ORIGINAL_NAME = "기존 Ranch";
    private static final String DESCRIPTION = "공유 프로젝트 설명";
    private static final LocalDateTime ORIGINAL_UPDATE_TIME = LocalDateTime.parse("2026-01-01T00:00:00");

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

    @Autowired
    private EntityManager entityManager;

    private long ranchId;
    private long ownerId;

    @BeforeEach
    void saveOwnedRanch() {
        ownerId = saveMember(memberRepository, 3201L, "ranch-owner").getId();
        ranchId = saveRanch(ranchRepository, ORIGINAL_NAME, DESCRIPTION).getId();
        saveMembership(jdbcTemplate, ranchId, ownerId, RanchRole.OWNER);
    }

    @Test
    @DisplayName("OWNER가 이름을 수정하면 수정 시각이 반영된 Ranch를 반환한다")
    void Ranch_이름_수정_성공() throws Exception {
        // given
        jdbcTemplate.update("UPDATE ranches SET updated_at = ? WHERE ranch_id = ?",
                ORIGINAL_UPDATE_TIME.atOffset(ZoneOffset.UTC), ranchId);
        entityManager.clear();

        // when / then
        mockMvc.perform(updateRequest(ownerId, ranchId).content("""
                        {"name":"  새 Ranch 이름  "}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ranchId").value(ranchId))
                .andExpect(jsonPath("$.data.name").value("새 Ranch 이름"))
                .andExpect(jsonPath("$.data.description").value(DESCRIPTION))
                .andExpect(jsonPath("$.data.githubRepository.fullName").value(REPOSITORY_NAME))
                .andExpect(jsonPath("$.data.githubRepository.htmlUrl").value(REPOSITORY_URL))
                .andExpect(jsonPath("$.data.myRole").value("OWNER"))
                .andExpect(jsonPath("$.data.updatedAt").isString());

        entityManager.clear();
        Ranch updated = ranchRepository.findById(ranchId).orElseThrow();
        assertThat(updated.getName()).isEqualTo("새 Ranch 이름");
        assertThat(updated.getUpdatedAt()).isAfter(ORIGINAL_UPDATE_TIME);
    }

    @Test
    @DisplayName("MEMBER는 403을 받고 비팀원과 없는 Ranch는 404를 받는다")
    void Ranch_이름_수정_실패_권한과_대상() throws Exception {
        // given
        long memberId = saveMember(memberRepository, 3202L, "ranch-member").getId();
        long outsiderId = saveMember(memberRepository, 3203L, "outsider").getId();
        saveMembership(jdbcTemplate, ranchId, memberId, RanchRole.MEMBER);
        String body = "{\"name\":\"변경 요청\"}";

        // when / then
        mockMvc.perform(updateRequest(memberId, ranchId).content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(updateRequest(outsiderId, ranchId).content(body))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(updateRequest(ownerId, Long.MAX_VALUE).content(body))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        assertThat(ranchRepository.findById(ranchId).orElseThrow().getName()).isEqualTo(ORIGINAL_NAME);
    }

    @ParameterizedTest
    @MethodSource("invalidRequests")
    @DisplayName("정상적인 이름 문자열이 없는 요청은 400으로 처리한다")
    void Ranch_이름_수정_실패_이름_검증(String body) throws Exception {
        // when / then
        mockMvc.perform(updateRequest(ownerId, ranchId).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    @DisplayName("유효하지 않은 Ranch ID는 400으로 처리한다")
    void Ranch_이름_수정_실패_Ranch_ID_검증() throws Exception {
        // when / then
        mockMvc.perform(updateRequest(ownerId, 0).content("{\"name\":\"새 이름\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    private static Stream<String> invalidRequests() {
        return Stream.of("{}", "{\"name\":null}", "{\"name\":\"   \"}", "{\"name\":123}",
                "{\"name\":\"" + "가".repeat(101) + "\"}");
    }

    private MockHttpServletRequestBuilder updateRequest(long requesterId, long targetRanchId) {
        return patch(ENDPOINT, targetRanchId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(requesterId))
                .contentType(MediaType.APPLICATION_JSON);
    }
}

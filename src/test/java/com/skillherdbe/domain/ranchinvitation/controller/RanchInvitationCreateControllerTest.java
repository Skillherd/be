package com.skillherdbe.domain.ranchinvitation.controller;

import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMember;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMembership;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveRanch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillherdbe.domain.alarm.store.BrowserSseStore;
import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.domain.ranch.repository.RanchRepository;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationCreateResDto;
import com.skillherdbe.domain.ranchinvitation.entity.RanchInvitation;
import com.skillherdbe.domain.ranchinvitation.mapper.RanchInvitationMapper;
import com.skillherdbe.global.security.JwtProvider;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RanchInvitationCreateControllerTest {

    private static final String ENDPOINT = "/api/v1/ranches/{ranchId}/invitations";
    private static final String REFUSE_ENDPOINT = "/api/v1/ranch-invitations/refuse";
    private static final LocalDateTime CREATED_AT = LocalDateTime.parse("2026-12-30T09:00:00.123456");
    private static final Duration VALIDITY = Duration.ofHours(24);

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtProvider jwtProvider;
    @Autowired
    private JsonMapper jsonMapper;
    @Autowired
    private RanchRepository ranchRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @MockitoBean(name = "authClock")
    private Clock clock;
    @MockitoBean
    private BrowserSseStore browserSseStore;
    @MockitoSpyBean
    private RanchInvitationMapper invitationMapper;

    private final List<Long> ranchIds = new ArrayList<>();
    private long ranchId;
    private long ownerId;
    private long memberId;
    private long targetId;

    @BeforeEach
    void saveRanchAndMembers() {
        given(clock.instant()).willReturn(CREATED_AT.plusNanos(789).toInstant(ZoneOffset.UTC));
        ownerId = saveMember(memberRepository, 5301L, "invitation-owner").getId();
        memberId = saveMember(memberRepository, 5302L, "invitation-member").getId();
        targetId = saveMember(memberRepository, 5303L, "invitation-recipient").getId();
        ranchId = createOwnedRanch("초대할 Ranch");
        saveMembership(jdbcTemplate, ranchId, memberId, RanchRole.MEMBER);
    }

    @AfterEach
    void cleanFixtures() {
        for (Long id : ranchIds) {
            jdbcTemplate.update("DELETE FROM ranch_invitations WHERE ranch_id = ?", id);
            jdbcTemplate.update("DELETE FROM member_ranches WHERE ranch_id = ?", id);
        }
        ranchRepository.deleteAllByIdInBatch(ranchIds);
        memberRepository.deleteAllByIdInBatch(List.of(ownerId, memberId, targetId));
    }

    @ParameterizedTest
    @EnumSource(RanchRole.class)
    @DisplayName("OWNER 또는 MEMBER 역할로 초대하면 24시간 뒤 만료되는 레코드의 모든 필드를 반환한다")
    void 초대_생성_성공(RanchRole role) throws Exception {
        // given
        doAnswer(invocation -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            assertThat(invitationCount(ranchId)).isEqualTo(1);
            return null;
        }).when(browserSseStore).sendToMember(eq(targetId), any());

        // when
        MvcResult result = mockMvc.perform(request(ownerId, ranchId, body(role, targetId)))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.code").value("201"))
                .andExpect(jsonPath("$.message").value("요청을 처리했습니다."))
                .andExpect(jsonPath("$.data.*", hasSize(13)))
                .andExpect(jsonPath("$.data.createdAt").value("2026-12-30T09:00:00.123456Z"))
                .andExpect(jsonPath("$.data.expiresAt").value("2026-12-31T09:00:00.123456Z"))
                .andExpect(jsonPath("$.data.isWatched").value(false))
                .andExpect(jsonPath("$.data.watchedAt", nullValue()))
                .andExpect(jsonPath("$.data.isAccepted").value(false))
                .andExpect(jsonPath("$.data.acceptedAt", nullValue()))
                .andExpect(jsonPath("$.data.isRefused").value(false))
                .andExpect(jsonPath("$.data.refusedAt", nullValue()))
                .andReturn();

        // then
        RanchInvitationCreateResDto response = jsonMapper.treeToValue(
                jsonMapper.readTree(result.getResponse().getContentAsByteArray()).required("data"),
                RanchInvitationCreateResDto.class);
        assertThat(response.invitationId()).isPositive();
        assertThat(response.ranchId()).isEqualTo(ranchId);
        assertThat(response.invitedByMemberId()).isEqualTo(ownerId);
        assertThat(response.targetMemberId()).isEqualTo(targetId);
        assertThat(response.role()).isEqualTo(role);
        assertThat(response.createdAt()).isEqualTo(CREATED_AT);
        assertThat(response.expiresAt()).isEqualTo(CREATED_AT.plus(VALIDITY));
        assertThat(savedInvitation(response.invitationId())).isEqualTo(response);
        assertThat(invitationCount(ranchId)).isEqualTo(1);
        verify(browserSseStore).sendToMember(eq(targetId), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"targetMemberId\":%d}",
            "{\"targetMemberId\":%d,\"role\":null}",
            "{\"targetMemberId\":%d,\"role\":\"ADMIN\"}",
            "{\"targetMemberId\":%d,\"role\":\"member\"}",
            "{\"targetMemberId\":%d,\"role\":0}"
    })
    @DisplayName("누락되었거나 OWNER 또는 MEMBER 문자열이 아닌 역할은 400으로 거절한다")
    void 초대_생성_실패_역할(String requestFormat) throws Exception {
        // when / then
        mockMvc.perform(request(ownerId, ranchId, requestFormat.formatted(targetId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        assertThat(invitationCount(ranchId)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"role\":\"MEMBER\"}",
            "{\"role\":\"MEMBER\",\"targetMemberId\":null}",
            "{\"role\":\"MEMBER\",\"targetMemberId\":0}",
            "{\"role\":\"MEMBER\",\"targetMemberId\":-1}",
            "{\"role\":\"MEMBER\",\"targetMemberId\":1.5}",
            "{\"role\":\"MEMBER\",\"targetMemberId\":\"12\"}",
            "{\"role\":\"MEMBER\",\"targetMemberId\":9223372036854775808}"
    })
    @DisplayName("대상 회원 ID가 없거나 양의 int64 정수가 아니면 400으로 거절한다")
    void 초대_생성_실패_대상_ID(String requestBody) throws Exception {
        // when / then
        mockMvc.perform(request(ownerId, ranchId, requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        assertThat(invitationCount(ranchId)).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "abc"})
    @DisplayName("Ranch ID가 양의 정수가 아니면 400으로 거절한다")
    void 초대_생성_실패_Ranch_ID(String invalidRanchId) throws Exception {
        // when / then
        mockMvc.perform(request(ownerId, invalidRanchId, body(RanchRole.MEMBER, targetId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        assertThat(invitationCount(ranchId)).isZero();
    }

    @Test
    @DisplayName("JWT 없이 초대를 보내면 401과 Bearer 인증 헤더를 반환한다")
    void 초대_생성_실패_인증_누락() throws Exception {
        // when / then
        mockMvc.perform(post(ENDPOINT, ranchId).contentType(MediaType.APPLICATION_JSON)
                        .content(body(RanchRole.MEMBER, targetId)))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        assertThat(invitationCount(ranchId)).isZero();
    }

    @Test
    @DisplayName("대상 Ranch의 MEMBER가 초대를 보내면 403으로 거절한다")
    void 초대_생성_실패_MEMBER_권한() throws Exception {
        // when / then
        mockMvc.perform(request(memberId, ranchId, body(RanchRole.MEMBER, targetId)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertThat(invitationCount(ranchId)).isZero();
    }

    @Test
    @DisplayName("Ranch가 없거나 요청자가 비팀원이거나 대상 회원이 없으면 404로 거절한다")
    void 초대_생성_실패_대상_없음() throws Exception {
        // when / then
        mockMvc.perform(request(ownerId, Long.MAX_VALUE, body(RanchRole.MEMBER, targetId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(request(targetId, ranchId, body(RanchRole.MEMBER, memberId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(request(ownerId, ranchId, body(RanchRole.MEMBER, Long.MAX_VALUE)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        assertThat(invitationCount(ranchId)).isZero();
    }

    @Test
    @DisplayName("기존 팀원 또는 본인을 초대하면 409로 거절한다")
    void 초대_생성_실패_기존_팀원() throws Exception {
        // when / then
        mockMvc.perform(request(ownerId, ranchId, body(RanchRole.OWNER, memberId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
        mockMvc.perform(request(ownerId, ranchId, body(RanchRole.MEMBER, ownerId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
        assertThat(invitationCount(ranchId)).isZero();
    }

    @Test
    @DisplayName("유효한 미수락 초대가 있으면 요청 역할을 바꿔도 기존 초대 한 건을 유지한다")
    void 초대_생성_실패_유효_초대_중복() throws Exception {
        // given
        savePriorInvitation(ranchId, CREATED_AT.plus(VALIDITY), false);

        // when / then
        mockMvc.perform(request(ownerId, ranchId, body(RanchRole.OWNER, targetId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
        assertThat(invitationCount(ranchId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT role FROM ranch_invitations WHERE ranch_id = ?",
                String.class, ranchId)).isEqualTo("MEMBER");
        verify(browserSseStore, never()).sendToMember(any(), any());
    }

    @Test
    @DisplayName("초대를 저장한 뒤 작업이 롤백되면 생성 이벤트를 보내지 않는다")
    void 초대_저장_롤백_후_이벤트_미발행() throws Exception {
        // given
        doThrow(new IllegalStateException("초대 응답 생성 실패"))
                .when(invitationMapper).toCreateResDto(any(RanchInvitation.class));

        // when / then
        mockMvc.perform(request(ownerId, ranchId, body(RanchRole.MEMBER, targetId)))
                .andExpect(status().isInternalServerError());
        assertThat(invitationCount(ranchId)).isZero();
        verify(browserSseStore, never()).sendToMember(any(), any());
    }

    @ParameterizedTest
    @EnumSource(PriorInvitation.class)
    @DisplayName("만료된 초대, 수락 이력 또는 다른 Ranch의 유효한 초대는 새 초대를 막지 않는다")
    void 초대_생성_성공_기존_초대_범위(PriorInvitation prior) throws Exception {
        // given
        switch (prior) {
            case EXPIRED -> savePriorInvitation(ranchId, CREATED_AT.minusSeconds(1), false);
            case AT_EXPIRY -> savePriorInvitation(ranchId, CREATED_AT, false);
            case ACCEPTED -> savePriorInvitation(ranchId, CREATED_AT.plusSeconds(3600), true);
            case OTHER_RANCH -> savePriorInvitation(createOwnedRanch("다른 Ranch"), CREATED_AT.plus(VALIDITY), false);
        }

        // when / then
        mockMvc.perform(request(ownerId, ranchId, body(RanchRole.OWNER, targetId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.targetMemberId").value(targetId))
                .andExpect(jsonPath("$.data.isAccepted").value(false));
        assertThat(invitationCount(ranchId)).isEqualTo(prior == PriorInvitation.OTHER_RANCH ? 1 : 2);
    }

    @Test
    @DisplayName("대상 회원이 초대를 거절하면 만료 전에도 OWNER가 새 초대를 보낼 수 있다")
    void 거절_후_재초대_성공() throws Exception {
        // given
        MvcResult original = mockMvc.perform(request(ownerId, ranchId, body(RanchRole.MEMBER, targetId)))
                .andExpect(status().isCreated())
                .andReturn();
        long originalId = invitationId(original);
        mockMvc.perform(patch(REFUSE_ENDPOINT)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(targetId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"invitationId\":%d}".formatted(originalId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isRefused").value(true));
        RanchInvitationCreateResDto refused = savedInvitation(originalId);
        assertThat(refused.expiresAt()).isAfter(CREATED_AT);

        // when
        MvcResult replacement = mockMvc.perform(request(ownerId, ranchId, body(RanchRole.MEMBER, targetId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.targetMemberId").value(targetId))
                .andExpect(jsonPath("$.data.isAccepted").value(false))
                .andExpect(jsonPath("$.data.isRefused").value(false))
                .andExpect(jsonPath("$.data.refusedAt", nullValue()))
                .andReturn();

        // then
        assertThat(invitationId(replacement)).isNotEqualTo(originalId);
        assertThat(savedInvitation(originalId)).isEqualTo(refused);
        assertThat(invitationCount(ranchId)).isEqualTo(2);
    }

    @Test
    @DisplayName("JSON 이외의 요청 본문을 415로 거절한다")
    void 초대_생성_실패_본문_형식() throws Exception {
        // when / then
        mockMvc.perform(request(ownerId, ranchId, body(RanchRole.MEMBER, targetId)).contentType(MediaType.TEXT_PLAIN))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
        assertThat(invitationCount(ranchId)).isZero();
    }

    private long createOwnedRanch(String name) {
        long id = saveRanch(ranchRepository, name, null).getId();
        ranchIds.add(id);
        saveMembership(jdbcTemplate, id, ownerId, RanchRole.OWNER);
        return id;
    }

    private void savePriorInvitation(long priorRanchId, LocalDateTime expiresAt, boolean accepted) {
        OffsetDateTime expires = expiresAt.atOffset(ZoneOffset.UTC);
        jdbcTemplate.update("""
                INSERT INTO ranch_invitations (ranch_id, invited_by_member_id, target_member_id, role,
                                               created_at, expires_at, is_watched, is_accepted, accepted_at)
                VALUES (?, ?, ?, 'MEMBER', ?, ?, FALSE, ?, ?)
                """, priorRanchId, ownerId, targetId, expires.minus(VALIDITY), expires,
                accepted, accepted ? CREATED_AT.atOffset(ZoneOffset.UTC) : null);
    }

    private RanchInvitationCreateResDto savedInvitation(long id) {
        return jdbcTemplate.queryForObject("SELECT * FROM ranch_invitations WHERE ranch_invitation_id = ?",
                (row, index) -> new RanchInvitationCreateResDto(
                        row.getLong("ranch_invitation_id"),
                        row.getLong("ranch_id"),
                        row.getLong("invited_by_member_id"),
                        row.getLong("target_member_id"),
                        RanchRole.valueOf(row.getString("role")),
                        readUtcDateTime(row, "created_at"),
                        readUtcDateTime(row, "expires_at"),
                        row.getBoolean("is_watched"), readUtcDateTime(row, "watched_at"),
                        row.getBoolean("is_accepted"), readUtcDateTime(row, "accepted_at"),
                        row.getBoolean("is_refused"), readUtcDateTime(row, "refused_at")
                ), id);
    }

    private LocalDateTime readUtcDateTime(ResultSet row, String column) throws SQLException {
        OffsetDateTime dateTime = row.getObject(column, OffsetDateTime.class);
        return dateTime == null ? null : dateTime.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    private long invitationCount(long targetRanchId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM ranch_invitations WHERE ranch_id = ?",
                Long.class, targetRanchId);
    }

    private long invitationId(MvcResult result) {
        return jsonMapper.readTree(result.getResponse().getContentAsByteArray())
                .required("data").required("invitationId").longValue();
    }

    private MockHttpServletRequestBuilder request(long requesterId, Object requestedRanchId, String requestBody) {
        return post(ENDPOINT, requestedRanchId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(requesterId))
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody);
    }

    private String body(RanchRole role, long targetMemberId) {
        return """
                {"role":"%s","targetMemberId":%d}
                """.formatted(role, targetMemberId);
    }

    private enum PriorInvitation {
        EXPIRED, AT_EXPIRY, ACCEPTED, OTHER_RANCH
    }
}

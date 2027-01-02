package com.skillherdbe.domain.ranchinvitation.controller;

import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMember;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMembership;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveRanch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillherdbe.domain.alarm.dto.RanchInvitationDecidedSseDto;
import com.skillherdbe.domain.alarm.store.BrowserSseStore;
import com.skillherdbe.domain.member.entity.Member;
import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.domain.ranch.entity.Ranch;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.domain.ranch.repository.RanchRepository;
import com.skillherdbe.domain.ranchinvitation.entity.RanchInvitation;
import com.skillherdbe.domain.ranchinvitation.repository.RanchInvitationRepository;
import com.skillherdbe.global.security.JwtProvider;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter.DataWithMediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RanchInvitationDecisionControllerTest {

    private static final String INVITATIONS = "/api/v1/ranch-invitations";
    private static final LocalDateTime NOW = LocalDateTime.parse("2026-12-31T09:00:00.123456");
    private static final String UTC_TIMESTAMP = "2026-12-31T09:00:00.123456Z";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtProvider jwtProvider;
    @Autowired
    private RanchRepository ranchRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private RanchInvitationRepository invitationRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @MockitoBean(name = "authClock")
    private Clock clock;
    @MockitoBean
    private BrowserSseStore browserSseStore;

    private Ranch ranch;
    private Member owner;
    private Member recipient;
    private long invitationId;

    @BeforeEach
    void savePendingInvitation() {
        given(clock.instant()).willReturn(NOW.plusNanos(789).toInstant(ZoneOffset.UTC));
        owner = saveMember(memberRepository, 6111L, "decision-owner");
        recipient = saveMember(memberRepository, 6112L, "decision-recipient");
        ranch = saveRanch(ranchRepository, "초대 결정 대상 Ranch", null);
        saveMembership(jdbcTemplate, ranch.getId(), owner.getId(), RanchRole.OWNER);
        invitationId = saveInvitation(NOW.minusHours(1));
    }

    @AfterEach
    void cleanFixtures() {
        jdbcTemplate.update("DELETE FROM ranch_invitations WHERE ranch_id = ?", ranch.getId());
        jdbcTemplate.update("DELETE FROM member_ranches WHERE ranch_id = ?", ranch.getId());
        ranchRepository.deleteAllByIdInBatch(List.of(ranch.getId()));
        memberRepository.deleteAllByIdInBatch(List.of(owner.getId(), recipient.getId()));
    }

    @Test
    @DisplayName("처음 수락하면 초대 역할로 가입하고 수락 상태와 시각을 반환한다")
    void 초대_최초_수락_성공() throws Exception {
        // when / then
        mockMvc.perform(decision(Decision.ACCEPT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.code").value("200"))
                .andExpect(jsonPath("$.data.invitationId").value(invitationId))
                .andExpect(jsonPath("$.data.ranchId").value(ranch.getId()))
                .andExpect(jsonPath("$.data.memberId").value(recipient.getId()))
                .andExpect(jsonPath("$.data.role").value("OWNER"))
                .andExpect(jsonPath("$.data.isAccepted").value(true))
                .andExpect(jsonPath("$.data.acceptedAt").value(UTC_TIMESTAMP));

        RanchInvitation invitation = loadInvitation(invitationId);
        assertThat(invitation.isAccepted()).isTrue();
        assertThat(invitation.getAcceptedAt()).isEqualTo(NOW);
        assertThat(invitation.isRefused()).isFalse();
        assertThat(recipientRoles()).containsExactly("OWNER");
        assertPublishedDecision(RanchInvitationDecidedSseDto.Decision.ACCEPTED);
    }

    @Test
    @DisplayName("처음 거절하면 거절 상태와 시각을 반환하고 Ranch 참여는 생기지 않는다")
    void 초대_최초_거절_성공() throws Exception {
        // when / then
        mockMvc.perform(decision(Decision.REFUSE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.code").value("200"))
                .andExpect(jsonPath("$.data.invitationId").value(invitationId))
                .andExpect(jsonPath("$.data.isRefused").value(true))
                .andExpect(jsonPath("$.data.refusedAt").value(UTC_TIMESTAMP));

        RanchInvitation invitation = loadInvitation(invitationId);
        assertThat(invitation.isRefused()).isTrue();
        assertThat(invitation.getRefusedAt()).isEqualTo(NOW);
        assertThat(invitation.isAccepted()).isFalse();
        assertThat(invitation.isWatched()).isFalse();
        assertThat(invitation.getWatchedAt()).isNull();
        assertThat(recipientRoles()).isEmpty();
        assertPublishedDecision(RanchInvitationDecidedSseDto.Decision.REFUSED);
    }

    @ParameterizedTest
    @EnumSource(Decision.class)
    @DisplayName("Ranch OWNER여도 초대 대상 회원과 다르면 수락 또는 거절할 수 없다")
    void 다른_회원의_초대_처리_실패(Decision decision) throws Exception {
        // when / then
        mockMvc.perform(decision(decision, owner.getId(), invitationId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertPending(invitationId);
        verify(browserSseStore, never()).sendToMember(any(), any());
    }

    @ParameterizedTest
    @EnumSource(Decision.class)
    @DisplayName("수락 후 거절과 거절 후 수락은 이미 처리된 초대로 응답한다")
    void 초대의_확정된_결과와_반대인_요청_실패(Decision following) throws Exception {
        // given
        Decision preceding = following == Decision.ACCEPT ? Decision.REFUSE : Decision.ACCEPT;
        mockMvc.perform(decision(preceding)).andExpect(status().isOk());

        // when / then
        mockMvc.perform(decision(following))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.message").value("이미 처리된 초대입니다."));
    }

    @Test
    @DisplayName("수락한 초대를 다시 수락하면 만료 후에도 현재 역할과 최초 수락 시각을 반환한다")
    void 수락_재요청_현재_Ranch_역할과_최초_수락_시각_반환() throws Exception {
        // given
        mockMvc.perform(decision(Decision.ACCEPT)).andExpect(status().isOk());
        jdbcTemplate.update("UPDATE member_ranches SET role = ? WHERE ranch_id = ? AND member_id = ?",
                RanchRole.MEMBER.name(), ranch.getId(), recipient.getId());
        given(clock.instant()).willReturn(NOW.plusDays(2).toInstant(ZoneOffset.UTC));

        // when / then
        mockMvc.perform(decision(Decision.ACCEPT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("MEMBER"))
                .andExpect(jsonPath("$.data.acceptedAt").value(UTC_TIMESTAMP));
        assertThat(loadInvitation(invitationId).getAcceptedAt()).isEqualTo(NOW);
        assertThat(recipientRoles()).containsExactly("MEMBER");
        verify(browserSseStore).sendToMember(eq(owner.getId()), any());
    }

    @Test
    @DisplayName("거절한 초대를 다시 거절하면 만료 후에도 최초 거절 시각을 반환한다")
    void 거절_재요청_최초_거절_시각_반환() throws Exception {
        // given
        mockMvc.perform(decision(Decision.REFUSE)).andExpect(status().isOk());
        given(clock.instant()).willReturn(NOW.plusDays(2).toInstant(ZoneOffset.UTC));

        // when / then
        mockMvc.perform(decision(Decision.REFUSE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.refusedAt").value(UTC_TIMESTAMP));
        assertThat(loadInvitation(invitationId).getRefusedAt()).isEqualTo(NOW);
        assertThat(recipientRoles()).isEmpty();
        verify(browserSseStore).sendToMember(eq(owner.getId()), any());
    }

    @Test
    @DisplayName("결과 알림 전송 준비에 실패해도 수락 결과와 Ranch 참여를 반환한다")
    void 알림_전송_실패에도_수락_성공() throws Exception {
        // given
        doThrow(new IllegalStateException("SSE 전송 준비 실패"))
                .when(browserSseStore).sendToMember(eq(owner.getId()), any());

        // when / then
        mockMvc.perform(decision(Decision.ACCEPT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isAccepted").value(true));
        assertThat(loadInvitation(invitationId).getAcceptedAt()).isEqualTo(NOW);
        assertThat(recipientRoles()).containsExactly("OWNER");
    }

    @Test
    @DisplayName("이전에 수락한 회원의 참여가 해제됐다면 재요청으로 다시 가입할 수 없다")
    void 참여_해제된_회원의_수락_재요청_실패() throws Exception {
        // given
        mockMvc.perform(decision(Decision.ACCEPT)).andExpect(status().isOk());
        jdbcTemplate.update("DELETE FROM member_ranches WHERE ranch_id = ? AND member_id = ?",
                ranch.getId(), recipient.getId());

        // when / then
        mockMvc.perform(decision(Decision.ACCEPT))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
        assertThat(loadInvitation(invitationId).getAcceptedAt()).isEqualTo(NOW);
        assertThat(recipientRoles()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(Decision.class)
    @DisplayName("현재 시각에 만료된 초대는 최초 수락 또는 거절할 수 없다")
    void 만료_경계의_최초_초대_처리_실패(Decision decision) throws Exception {
        // given
        long expiredInvitationId = saveInvitation(NOW.minusDays(1));

        // when / then
        mockMvc.perform(decision(decision, recipient.getId(), expiredInvitationId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
        assertPending(expiredInvitationId);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"invitationId\": 0}", "{\"invitationId\": \"1\"}",
            "{\"invitationId\": 1.5}", "{\"invitationId\": 9223372036854775808}"})
    @DisplayName("수락과 거절은 양의 int64 초대 ID를 요구한다")
    void 유효하지_않은_초대_ID_요청_실패(String body) throws Exception {
        // when / then
        for (Decision decision : Decision.values()) {
            mockMvc.perform(decision(decision).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        }
        assertPending(invitationId);
    }

    private long saveInvitation(LocalDateTime createdAt) {
        return invitationRepository.saveAndFlush(RanchInvitation.create(ranch, owner, recipient, RanchRole.OWNER, createdAt))
                .getId();
    }

    private MockHttpServletRequestBuilder decision(Decision decision) {
        return decision(decision, recipient.getId(), invitationId);
    }

    private MockHttpServletRequestBuilder decision(Decision decision, long memberId, long id) {
        return request(decision.method, INVITATIONS + decision.path)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(memberId))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"invitationId\": %d}".formatted(id));
    }

    private RanchInvitation loadInvitation(long id) {
        return invitationRepository.findById(id).orElseThrow();
    }

    private void assertPublishedDecision(RanchInvitationDecidedSseDto.Decision expected) {
        ArgumentCaptor<Supplier<SseEmitter.SseEventBuilder>> event = ArgumentCaptor.captor();
        verify(browserSseStore).sendToMember(eq(owner.getId()), event.capture());
        assertThat(event.getValue().get().build()).extracting(DataWithMediaType::getData)
                .anySatisfy(data -> assertThat(data).isInstanceOfSatisfying(RanchInvitationDecidedSseDto.class, payload -> {
                    assertThat(payload.decision()).isEqualTo(expected);
                    assertThat(payload.ranchId()).isEqualTo(ranch.getId().toString());
                }));
    }

    private List<String> recipientRoles() {
        return jdbcTemplate.queryForList("SELECT role FROM member_ranches WHERE ranch_id = ? AND member_id = ?",
                String.class, ranch.getId(), recipient.getId());
    }

    private void assertPending(long id) {
        RanchInvitation invitation = loadInvitation(id);
        assertThat(invitation.isAccepted()).isFalse();
        assertThat(invitation.getAcceptedAt()).isNull();
        assertThat(invitation.isRefused()).isFalse();
        assertThat(invitation.getRefusedAt()).isNull();
        assertThat(recipientRoles()).isEmpty();
    }

    private enum Decision {
        ACCEPT(HttpMethod.POST, "/accept"), REFUSE(HttpMethod.PATCH, "/refuse");

        private final HttpMethod method;
        private final String path;

        Decision(HttpMethod method, String path) {
            this.method = method;
            this.path = path;
        }
    }
}

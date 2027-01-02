package com.skillherdbe.domain.ranchinvitation.controller;

import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMember;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMembership;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveRanch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillherdbe.domain.alarm.store.BrowserSseStore;
import com.skillherdbe.domain.github.exception.GithubErrorCode;
import com.skillherdbe.domain.github.service.GithubRepositoryService;
import com.skillherdbe.domain.member.entity.Member;
import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.domain.ranch.entity.Ranch;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.domain.ranch.repository.RanchRepository;
import com.skillherdbe.domain.ranchinvitation.entity.RanchInvitation;
import com.skillherdbe.domain.ranchinvitation.repository.RanchInvitationRepository;
import com.skillherdbe.global.exception.CustomException;
import com.skillherdbe.global.security.JwtProvider;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RanchInvitationBatchControllerTest {

    private static final String ENDPOINT = "/api/v1/ranches/{ranchId}/invitations/import-contributors";
    private static final LocalDateTime NOW = LocalDateTime.parse("2027-01-01T08:30:00.123456");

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
    private RanchInvitationRepository invitationRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @MockitoBean(name = "authClock")
    private Clock clock;
    @MockitoBean
    private GithubRepositoryService githubRepositoryService;
    @MockitoBean
    private BrowserSseStore browserSseStore;

    private final List<Long> memberIds = new ArrayList<>();
    private Member owner;
    private Ranch ranch;

    @BeforeEach
    void saveOwnedRanch() {
        given(clock.instant()).willReturn(NOW.plusNanos(789).toInstant(ZoneOffset.UTC));
        owner = saveAccount(7301L, "batch-owner");
        ranch = saveRanch(ranchRepository, "일괄 초대 대상 Ranch", null);
        saveMembership(jdbcTemplate, ranch.getId(), owner.getId(), RanchRole.OWNER);
    }

    @AfterEach
    void cleanFixtures() {
        jdbcTemplate.update("DELETE FROM ranch_invitations WHERE ranch_id = ?", ranch.getId());
        jdbcTemplate.update("DELETE FROM member_ranches WHERE ranch_id = ?", ranch.getId());
        ranchRepository.deleteById(ranch.getId());
        memberRepository.deleteAllByIdInBatch(memberIds);
    }

    @Test
    @DisplayName("GitHub 협업자를 분류하고 새 초대의 전체 행과 집계를 반환한다")
    void 협업자_유형별_집계와_일괄_초대_생성_성공() throws Exception {
        // given
        Member target = saveAccount(7302L, "batch-target");
        Member member = saveAccount(7303L, "batch-member");
        Member pending = saveAccount(7304L, "batch-pending");
        saveMembership(jdbcTemplate, ranch.getId(), member.getId(), RanchRole.MEMBER);
        invitationRepository.saveAndFlush(RanchInvitation.create(ranch, owner, member, RanchRole.MEMBER, NOW.minusHours(1)));
        invitationRepository.saveAndFlush(RanchInvitation.create(ranch, owner, pending, RanchRole.MEMBER, NOW.minusHours(1)));
        given(githubRepositoryService.listCollaboratorGithubIds(ranch.getGithubRepositoryId()))
                .willReturn(Set.of(target.getGithubId(), member.getGithubId(), pending.getGithubId(), 7399L));

        // when
        MvcResult response = mockMvc.perform(importContributors(owner.getId(), ranch.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.code").value("200"))
                .andReturn();

        // then
        JsonNode data = jsonMapper.readTree(response.getResponse().getContentAsByteArray()).required("data");
        long invitationId = data.required("created").required(0).required("invitationId").asLong();
        assertThat(data).isEqualTo(jsonMapper.readTree("""
                {
                  "created": [{
                    "invitationId": %d,
                    "ranchId": %d,
                    "invitedByMemberId": %d,
                    "targetMemberId": %d,
                    "role": "MEMBER",
                    "createdAt": "2027-01-01T08:30:00.123456Z",
                    "expiresAt": "2027-01-02T08:30:00.123456Z",
                    "isWatched": false,
                    "watchedAt": null,
                    "isAccepted": false,
                    "acceptedAt": null,
                    "isRefused": false,
                    "refusedAt": null
                  }],
                  "counts": {"created": 1, "alreadyMembers": 1, "alreadyInvited": 1, "unregistered": 1}
                }
                """.formatted(invitationId, ranch.getId(), owner.getId(), target.getId())));
        RanchInvitation stored = invitationRepository.findById(invitationId).orElseThrow();
        assertThat(stored.getCreatedAt()).isEqualTo(NOW);
        assertThat(stored.getExpiresAt()).isEqualTo(NOW.plusDays(1));
        assertThat(invitationCount()).isEqualTo(3);
        verify(browserSseStore).sendToMember(eq(target.getId()), any());
        verify(browserSseStore).sendToMember(any(), any());
    }

    @Test
    @DisplayName("이미 거절했거나 만료 시각에 도달한 초대의 대상은 새 초대를 받는다")
    void 만료된_초대와_거절된_초대의_대상_재초대_성공() throws Exception {
        // given
        Member expired = saveAccount(7305L, "batch-expired");
        Member refused = saveAccount(7306L, "batch-refused");
        invitationRepository.saveAndFlush(RanchInvitation.create(ranch, owner, expired, RanchRole.MEMBER, NOW.minusDays(1)));
        RanchInvitation refusedInvitation = RanchInvitation.create(ranch, owner, refused, RanchRole.MEMBER, NOW.minusHours(1));
        refusedInvitation.markRefused(NOW.minusMinutes(30));
        invitationRepository.saveAndFlush(refusedInvitation);
        given(githubRepositoryService.listCollaboratorGithubIds(ranch.getGithubRepositoryId()))
                .willReturn(Set.of(expired.getGithubId(), refused.getGithubId()));

        // when / then
        mockMvc.perform(importContributors(owner.getId(), ranch.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.created.length()").value(2))
                .andExpect(jsonPath("$.data.counts.created").value(2))
                .andExpect(jsonPath("$.data.counts.alreadyInvited").value(0));
        assertThat(invitationCount()).isEqualTo(4);
        verify(browserSseStore).sendToMember(eq(expired.getId()), any());
        verify(browserSseStore).sendToMember(eq(refused.getId()), any());
        verify(browserSseStore, times(2)).sendToMember(any(), any());
    }

    @Test
    @DisplayName("직접 협업자가 없는 저장소는 빈 초대 목록과 0 집계를 반환한다")
    void 빈_협업자_목록_처리_성공() throws Exception {
        // given
        given(githubRepositoryService.listCollaboratorGithubIds(ranch.getGithubRepositoryId())).willReturn(Set.of());

        // when / then
        mockMvc.perform(importContributors(owner.getId(), ranch.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.created").isEmpty())
                .andExpect(jsonPath("$.data.counts.created").value(0))
                .andExpect(jsonPath("$.data.counts.alreadyMembers").value(0))
                .andExpect(jsonPath("$.data.counts.alreadyInvited").value(0))
                .andExpect(jsonPath("$.data.counts.unregistered").value(0));
        assertThat(invitationCount()).isZero();
        verify(browserSseStore, never()).sendToMember(any(), any());
    }

    @ParameterizedTest
    @EnumSource(Access.class)
    @DisplayName("Ranch 접근 범위와 OWNER 권한을 GitHub 조회 전에 확인한다")
    void OWNER_권한이_없는_요청_실패(Access access) throws Exception {
        // given
        Member requester = saveAccount(7307L, "batch-requester");
        if (access == Access.MEMBER) {
            saveMembership(jdbcTemplate, ranch.getId(), requester.getId(), RanchRole.MEMBER);
        }
        long requestedRanchId = access == Access.MISSING_RANCH ? Long.MAX_VALUE : ranch.getId();

        // when / then
        mockMvc.perform(importContributors(requester.getId(), requestedRanchId))
                .andExpect(access == Access.MEMBER ? status().isForbidden() : status().isNotFound())
                .andExpect(jsonPath("$.code").value(access == Access.MEMBER ? "FORBIDDEN" : "NOT_FOUND"));
        verifyNoInteractions(githubRepositoryService);
        assertThat(invitationCount()).isZero();
    }

    @Test
    @DisplayName("GitHub 조회 실패는 502를 반환하고 일괄 초대를 생성하지 않는다")
    void GitHub_조회_실패_일괄_초대_중단() throws Exception {
        // given
        given(githubRepositoryService.listCollaboratorGithubIds(ranch.getGithubRepositoryId()))
                .willThrow(new CustomException(GithubErrorCode.GITHUB_API_UNAVAILABLE));

        // when / then
        mockMvc.perform(importContributors(owner.getId(), ranch.getId()))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("GITHUB_API_UNAVAILABLE"));
        assertThat(invitationCount()).isZero();
    }

    private Member saveAccount(long githubId, String login) {
        Member member = saveMember(memberRepository, githubId, login);
        memberIds.add(member.getId());
        return member;
    }

    private MockHttpServletRequestBuilder importContributors(long requesterId, long ranchId) {
        return post(ENDPOINT, ranchId).header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(requesterId));
    }

    private long invitationCount() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM ranch_invitations WHERE ranch_id = ?",
                Long.class, ranch.getId());
    }

    private enum Access {
        MEMBER, OUTSIDER, MISSING_RANCH
    }
}

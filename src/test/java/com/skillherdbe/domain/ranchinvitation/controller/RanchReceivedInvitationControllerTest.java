package com.skillherdbe.domain.ranchinvitation.controller;

import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMember;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveMembership;
import static com.skillherdbe.domain.ranch.RanchTestFixtures.saveRanch;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.skillherdbe.domain.member.entity.Member;
import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.domain.ranch.entity.Ranch;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.domain.ranch.repository.RanchRepository;
import com.skillherdbe.domain.ranchinvitation.entity.RanchInvitation;
import com.skillherdbe.domain.ranchinvitation.repository.RanchInvitationRepository;
import com.skillherdbe.global.security.JwtProvider;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.persistence.EntityManagerFactory;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RanchReceivedInvitationControllerTest {

    private static final String ENDPOINT = "/api/v1/ranch-invitations/me";
    private static final String UNREAD_COUNT_ENDPOINT = ENDPOINT + "/unread-count";
    private static final String WATCH_ENDPOINT = "/api/v1/ranch-invitations/{invitationId}/watch";
    private static final String RANCH_NAME = "해커톤 프로젝트";
    private static final String RANCH_DESCRIPTION = "API와 테스트를 함께 개발합니다.";
    private static final LocalDateTime NOW = LocalDateTime.parse("2026-12-30T09:00:00.123456");
    private static final LocalDateTime CREATED_AT = LocalDateTime.parse("2026-12-30T08:30:00");
    private static final LocalDateTime WATCHED_AT = LocalDateTime.parse("2026-12-30T08:40:00");
    private static final LocalDateTime REFUSED_AT = LocalDateTime.parse("2026-12-30T08:50:00");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtProvider jwtProvider;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private RanchRepository ranchRepository;
    @Autowired
    private RanchInvitationRepository invitationRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private EntityManagerFactory entityManagerFactory;
    @MockitoBean(name = "authClock")
    private Clock clock;
    @Value("${app.jwt.secret}")
    private String jwtSecret;
    @Value("${app.jwt.issuer}")
    private String jwtIssuer;

    private final List<Long> ranchIds = new ArrayList<>();
    private final List<Long> memberIds = new ArrayList<>();
    private Member inviter;
    private Member recipient;
    private Ranch ranch;

    @BeforeEach
    void saveRanchAndMembers() {
        given(clock.instant()).willReturn(NOW.plusNanos(789).toInstant(ZoneOffset.UTC));
        inviter = createMember(6101L, "ranch-inviter");
        recipient = createMember(6102L, "invitation-recipient");
        ranch = createRanch(RANCH_NAME, RANCH_DESCRIPTION);
    }

    @AfterEach
    void cleanFixtures() {
        for (Long ranchId : ranchIds) {
            jdbcTemplate.update("DELETE FROM ranch_invitations WHERE ranch_id = ?", ranchId);
            jdbcTemplate.update("DELETE FROM member_ranches WHERE ranch_id = ?", ranchId);
        }
        ranchRepository.deleteAllByIdInBatch(ranchIds);
        memberRepository.deleteAllByIdInBatch(memberIds);
    }

    @Test
    @DisplayName("기본 페이지로 요청하면 Ranch와 발신자, UTC 시각 및 읽음·거절 상태를 반환한다")
    void 기본_페이지와_응답_형식_확인() throws Exception {
        // given
        long invitationId = createInvitation(ranch, recipient, RanchRole.MEMBER, CREATED_AT);
        Ranch withoutDescription = createRanch("설명 없는 Ranch", null);
        long otherInvitationId = createInvitation(
                withoutDescription, recipient, RanchRole.OWNER, CREATED_AT.minusMinutes(1));

        // when / then
        mockMvc.perform(listRequest(recipient))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.code").value("200"))
                .andExpect(jsonPath("$.message").value("요청을 처리했습니다."))
                .andExpect(jsonPath("$.data.*", hasSize(4)))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(20))
                .andExpect(jsonPath("$.data.hasNext").value(false))
                .andExpect(jsonPath("$.data.content", hasSize(2)))
                .andExpect(jsonPath("$.data.content[0].*", hasSize(10)))
                .andExpect(jsonPath("$.data.content[0].invitationId").value(invitationId))
                .andExpect(jsonPath("$.data.content[0].ranch.ranchId").value(ranch.getId()))
                .andExpect(jsonPath("$.data.content[0].ranch.name").value(RANCH_NAME))
                .andExpect(jsonPath("$.data.content[0].ranch.description").value(RANCH_DESCRIPTION))
                .andExpect(jsonPath("$.data.content[0].invitedBy.memberId").value(inviter.getId()))
                .andExpect(jsonPath("$.data.content[0].invitedBy.githubLogin").value(inviter.getGithubLogin()))
                .andExpect(jsonPath("$.data.content[0].invitedBy.name", nullValue()))
                .andExpect(jsonPath("$.data.content[0].role").value("MEMBER"))
                .andExpect(jsonPath("$.data.content[0].createdAt").value("2026-12-30T08:30:00Z"))
                .andExpect(jsonPath("$.data.content[0].expiresAt").value("2026-12-31T08:30:00Z"))
                .andExpect(jsonPath("$.data.content[0].isWatched").value(false))
                .andExpect(jsonPath("$.data.content[0].watchedAt", nullValue()))
                .andExpect(jsonPath("$.data.content[0].isRefused").value(false))
                .andExpect(jsonPath("$.data.content[0].refusedAt", nullValue()))
                .andExpect(jsonPath("$.data.content[1].invitationId").value(otherInvitationId))
                .andExpect(jsonPath("$.data.content[1].role").value("OWNER"))
                .andExpect(jsonPath("$.data.content[1].ranch.description", nullValue()));
    }

    @ParameterizedTest
    @CsvSource({"false, false, true", "true, false, true", "false, true, true", "true, true, false"})
    @DisplayName("읽음과 거절이 모두 true인 초대만 제외하고 조회된 초대의 상태는 저장값을 반환한다")
    void 읽음과_거절_상태별_노출_확인(boolean watched, boolean refused, boolean visible) throws Exception {
        // given
        long invitationId = createInvitation(ranch, recipient, RanchRole.MEMBER, CREATED_AT);
        updateInvitationStatus(invitationId, watched, refused);

        // when / then
        ResultActions response = mockMvc.perform(listRequest(recipient))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(visible ? 1 : 0)))
                .andExpect(jsonPath("$.data.hasNext").value(false));
        if (visible) {
            response.andExpect(jsonPath("$.data.content[0].invitationId").value(invitationId))
                    .andExpect(jsonPath("$.data.content[0].isWatched").value(watched))
                    .andExpect(jsonPath("$.data.content[0].watchedAt",
                            equalTo(watched ? "2026-12-30T08:40:00Z" : null)))
                    .andExpect(jsonPath("$.data.content[0].isRefused").value(refused))
                    .andExpect(jsonPath("$.data.content[0].refusedAt",
                            equalTo(refused ? "2026-12-30T08:50:00Z" : null)));
        }
    }

    @Test
    @DisplayName("발신자와 Ranch가 같아도 로그인 회원이 대상인 초대만 반환한다")
    void 본인에게_온_초대만_반환() throws Exception {
        // given
        Member otherRecipient = createMember(6103L, "other-recipient");
        long ownId = createInvitation(ranch, recipient, RanchRole.MEMBER, CREATED_AT);
        long otherId = createInvitation(ranch, otherRecipient, RanchRole.MEMBER, CREATED_AT);

        // when / then
        mockMvc.perform(listRequest(recipient))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(1)))
                .andExpect(jsonPath("$.data.content[0].invitationId").value(ownId));
        mockMvc.perform(listRequest(otherRecipient))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(1)))
                .andExpect(jsonPath("$.data.content[0].invitationId").value(otherId));
    }

    @Test
    @DisplayName("수락 이력이 있거나 해당 Ranch의 OWNER 또는 MEMBER이면 초대를 제외한다")
    void 수락한_초대와_참여_중_Ranch_제외() throws Exception {
        // given
        long acceptedId = createInvitation(ranch, recipient, RanchRole.MEMBER, CREATED_AT);
        jdbcTemplate.update("UPDATE ranch_invitations SET is_accepted = TRUE, accepted_at = ? WHERE ranch_invitation_id = ?",
                WATCHED_AT.atOffset(ZoneOffset.UTC), acceptedId);
        Ranch owned = createRanch("OWNER로 참여한 Ranch", null);
        saveMembership(jdbcTemplate, owned.getId(), recipient.getId(), RanchRole.OWNER);
        createInvitation(owned, recipient, RanchRole.MEMBER, CREATED_AT);
        Ranch joined = createRanch("MEMBER로 참여한 Ranch", null);
        saveMembership(jdbcTemplate, joined.getId(), recipient.getId(), RanchRole.MEMBER);
        createInvitation(joined, recipient, RanchRole.OWNER, CREATED_AT);
        long visibleId = createInvitation(createRanch("미참여 Ranch", null), recipient, RanchRole.MEMBER, CREATED_AT);

        // when / then
        mockMvc.perform(listRequest(recipient))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(1)))
                .andExpect(jsonPath("$.data.content[0].invitationId").value(visibleId));
    }

    @Test
    @DisplayName("만료 기준 시각보다 1마이크로초 뒤에 만료되는 초대만 목록에 포함한다")
    void 만료_시각_경계_확인() throws Exception {
        // given
        LocalDateTime expiresAtNow = NOW.minusHours(24);
        createInvitation(ranch, recipient, RanchRole.MEMBER, expiresAtNow.minusNanos(1_000));
        createInvitation(createRanch("만료 시각과 동일", null), recipient, RanchRole.MEMBER, expiresAtNow);
        long visibleId = createInvitation(createRanch("아직 유효한 Ranch", null), recipient, RanchRole.MEMBER,
                expiresAtNow.plusNanos(1_000));

        // when / then
        mockMvc.perform(listRequest(recipient))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(1)))
                .andExpect(jsonPath("$.data.content[0].invitationId").value(visibleId))
                .andExpect(jsonPath("$.data.content[0].expiresAt").value("2026-12-30T09:00:00.123457Z"));
    }

    @Test
    @DisplayName("Ranch 삭제가 커밋되면 목록에서 연결된 초대가 사라진다")
    void 삭제된_Ranch의_초대_제외() throws Exception {
        // given
        long invitationId = createInvitation(ranch, recipient, RanchRole.MEMBER, CREATED_AT);
        mockMvc.perform(listRequest(recipient))
                .andExpect(jsonPath("$.data.content[0].invitationId").value(invitationId));

        // when
        mockMvc.perform(delete("/api/v1/ranches/{ranchId}", ranch.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer(inviter)))
                .andExpect(status().isNoContent());

        // then
        mockMvc.perform(listRequest(recipient))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(0)))
                .andExpect(jsonPath("$.data.hasNext").value(false));
    }

    @Test
    @DisplayName("한 SQL로 유효 초대를 생성 시각과 ID 내림차순으로 조회하고 다음 페이지를 판정한다")
    void 정렬과_페이지_경계_확인() throws Exception {
        // given
        long olderId = createInvitation(ranch, recipient, RanchRole.MEMBER, CREATED_AT.minusMinutes(1));
        long smallerId = createInvitation(createRanch("첫 번째 동시 초대", null), recipient, RanchRole.MEMBER, CREATED_AT);
        long largerId = createInvitation(createRanch("두 번째 동시 초대", null), recipient, RanchRole.MEMBER, CREATED_AT);
        long hiddenId = createInvitation(createRanch("읽고 거절한 Ranch", null), recipient, RanchRole.MEMBER,
                CREATED_AT.plusMinutes(1));
        updateInvitationStatus(hiddenId, true, true);
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        long previousStatements = statistics.getPrepareStatementCount();

        // when / then
        mockMvc.perform(listRequest(recipient).param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(2)))
                .andExpect(jsonPath("$.data.content[0].invitationId").value(largerId))
                .andExpect(jsonPath("$.data.content[1].invitationId").value(smallerId))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(2))
                .andExpect(jsonPath("$.data.hasNext").value(true));
        assertThat(statistics.getPrepareStatementCount() - previousStatements).isEqualTo(1L);

        mockMvc.perform(listRequest(recipient).param("page", "2").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(1)))
                .andExpect(jsonPath("$.data.content[0].invitationId").value(olderId))
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.hasNext").value(false));
        mockMvc.perform(listRequest(recipient).param("page", "3").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(0)))
                .andExpect(jsonPath("$.data.page").value(3))
                .andExpect(jsonPath("$.data.hasNext").value(false));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 100})
    @DisplayName("페이지 크기 경계를 허용하고 조회 구간에 마지막 초대가 포함되면 hasNext는 false다")
    void 페이지_크기_경계_확인(int size) throws Exception {
        // given
        createInvitation(ranch, recipient, RanchRole.MEMBER, CREATED_AT);

        // when / then
        mockMvc.perform(listRequest(recipient).param("size", Integer.toString(size)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(1)))
                .andExpect(jsonPath("$.data.size").value(size))
                .andExpect(jsonPath("$.data.hasNext").value(false));
    }

    @ParameterizedTest
    @CsvSource({"0,20", "-1,20", "abc,20", "2147483648,20", "1,0", "1,101", "1,abc", "2147483647,20"})
    @DisplayName("페이지 값이나 JPA의 오프셋 범위를 벗어나면 400 INVALID_REQUEST를 반환한다")
    void 잘못된_페이징_입력_거절(String page, String size) throws Exception {
        // when / then
        mockMvc.perform(listRequest(recipient).param("page", page).param("size", size))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value("FAIL"))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    @DisplayName("JWT 누락, 잘못된 토큰과 만료된 토큰에 해당하는 401 응답을 반환한다")
    void JWT_인증_오류_확인() throws Exception {
        // when / then
        expectUnauthorized(get(ENDPOINT), "UNAUTHORIZED");
        expectUnauthorized(get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token"), "INVALID_TOKEN");
        expectUnauthorized(get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredToken()), "EXPIRED_TOKEN");
    }

    @Test
    @DisplayName("받은 초대 목록의 조건을 만족하는 미열람 초대를 전체 집계한다")
    void 안_읽은_초대_전체_개수_조회_성공() throws Exception {
        // given
        for (int index = 0; index < 21; index++) {
            Ranch invitedRanch = createRanch("안 읽은 초대 Ranch " + index, null);
            createInvitation(invitedRanch, recipient, RanchRole.MEMBER, CREATED_AT);
        }
        long refusedUnread = createInvitation(ranch, recipient, RanchRole.MEMBER, CREATED_AT);
        updateInvitationStatus(refusedUnread, false, true);
        long watched = createInvitation(ranch, recipient, RanchRole.MEMBER, CREATED_AT);
        updateInvitationStatus(watched, true, false);
        long watchedAndRefused = createInvitation(ranch, recipient, RanchRole.MEMBER, CREATED_AT);
        updateInvitationStatus(watchedAndRefused, true, true);
        createInvitation(ranch, recipient, RanchRole.MEMBER, NOW.minusDays(1));
        RanchInvitation accepted = RanchInvitation.create(ranch, inviter, recipient, RanchRole.MEMBER, CREATED_AT);
        accepted.markAccepted(NOW);
        invitationRepository.saveAndFlush(accepted);
        Ranch joinedRanch = createRanch("이미 참여한 Ranch", null);
        saveMembership(jdbcTemplate, joinedRanch.getId(), recipient.getId(), RanchRole.MEMBER);
        createInvitation(joinedRanch, recipient, RanchRole.MEMBER, CREATED_AT);
        Member otherRecipient = createMember(6103L, "other-unread-recipient");
        createInvitation(ranch, otherRecipient, RanchRole.MEMBER, CREATED_AT);

        // when / then
        mockMvc.perform(get(UNREAD_COUNT_ENDPOINT).header(HttpHeaders.AUTHORIZATION, bearer(recipient)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.unreadCount").value(22));
    }

    @Test
    @DisplayName("안 읽은 초대가 없으면 개수는 0이고 미인증 요청은 거절한다")
    void 안_읽은_초대_0건과_인증_확인() throws Exception {
        // when / then
        mockMvc.perform(get(UNREAD_COUNT_ENDPOINT).header(HttpHeaders.AUTHORIZATION, bearer(recipient)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(0));
        expectUnauthorized(get(UNREAD_COUNT_ENDPOINT), "UNAUTHORIZED");
        expectUnauthorized(get(UNREAD_COUNT_ENDPOINT)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredToken()), "EXPIRED_TOKEN");
    }

    @Test
    @DisplayName("초대 대상이 본문 없이 읽음 처리를 반복해도 최초 읽음 시각을 유지한다")
    void 초대_읽음_처리와_최초_시각_유지_성공() throws Exception {
        // given
        long invitationId = createInvitation(ranch, recipient, RanchRole.MEMBER, CREATED_AT);
        String authorization = bearer(recipient);
        String watchedAt = NOW.toInstant(ZoneOffset.UTC).toString();

        // when
        ResultActions first = mockMvc.perform(patch(WATCH_ENDPOINT, invitationId)
                .header(HttpHeaders.AUTHORIZATION, authorization));
        given(clock.instant()).willReturn(NOW.plusMinutes(1).toInstant(ZoneOffset.UTC));
        ResultActions repeated = mockMvc.perform(patch(WATCH_ENDPOINT, invitationId)
                .header(HttpHeaders.AUTHORIZATION, authorization));

        // then
        for (ResultActions response : List.of(first, repeated)) {
            response.andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("SUCCESS"))
                    .andExpect(jsonPath("$.data.invitationId").value(invitationId))
                    .andExpect(jsonPath("$.data.isWatched").value(true))
                    .andExpect(jsonPath("$.data.watchedAt").value(watchedAt));
        }
        RanchInvitation saved = invitationRepository.findById(invitationId).orElseThrow();
        assertThat(saved.isWatched()).isTrue();
        assertThat(saved.getWatchedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("목록 조회 후 미확인 상태가 유지되며 읽음과 거절을 기록한 이후의 조회에는 두 상태가 반영된다")
    void 읽음과_거절_커밋_후_재조회() throws Exception {
        // given
        long invitationId = createInvitation(ranch, recipient, RanchRole.MEMBER, CREATED_AT);

        // when / then
        mockMvc.perform(listRequest(recipient))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].isWatched").value(false));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT is_watched FROM ranch_invitations WHERE ranch_invitation_id = ?", Boolean.class, invitationId))
                .isFalse();

        updateInvitationStatus(invitationId, true, false);
        mockMvc.perform(listRequest(recipient))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].invitationId").value(invitationId))
                .andExpect(jsonPath("$.data.content[0].isWatched").value(true))
                .andExpect(jsonPath("$.data.content[0].watchedAt").value("2026-12-30T08:40:00Z"));

        updateInvitationStatus(invitationId, true, true);
        mockMvc.perform(listRequest(recipient))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content", hasSize(0)))
                .andExpect(jsonPath("$.data.hasNext").value(false));
    }

    private Member createMember(long githubId, String login) {
        Member member = saveMember(memberRepository, githubId, login);
        memberIds.add(member.getId());
        return member;
    }

    private Ranch createRanch(String name, String description) {
        Ranch created = saveRanch(ranchRepository, name, description);
        ranchIds.add(created.getId());
        saveMembership(jdbcTemplate, created.getId(), inviter.getId(), RanchRole.OWNER);
        return created;
    }

    private long createInvitation(Ranch invitedRanch, Member targetMember, RanchRole role, LocalDateTime createdAt) {
        return invitationRepository.saveAndFlush(
                RanchInvitation.create(invitedRanch, inviter, targetMember, role, createdAt)).getId();
    }

    private void updateInvitationStatus(long invitationId, boolean watched, boolean refused) {
        jdbcTemplate.update("""
                UPDATE ranch_invitations
                SET is_watched = ?, watched_at = ?, is_refused = ?, refused_at = ?
                WHERE ranch_invitation_id = ?
                """, watched, watched ? WATCHED_AT.atOffset(ZoneOffset.UTC) : null,
                refused, refused ? REFUSED_AT.atOffset(ZoneOffset.UTC) : null, invitationId);
    }

    private MockHttpServletRequestBuilder listRequest(Member member) {
        return get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, bearer(member));
    }

    private String bearer(Member member) {
        return "Bearer " + jwtProvider.createAccessToken(member.getId());
    }

    private void expectUnauthorized(MockHttpServletRequestBuilder request, String code) throws Exception {
        mockMvc.perform(request)
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.status").value("FAIL"))
                .andExpect(jsonPath("$.code").value(code));
    }

    private String expiredToken() {
        LocalDateTime issuedAt = LocalDateTime.parse("2020-01-01T00:00:00");
        return Jwts.builder()
                .issuer(jwtIssuer)
                .subject(recipient.getId().toString())
                .issuedAt(Date.from(issuedAt.toInstant(ZoneOffset.UTC)))
                .expiration(Date.from(issuedAt.plusMinutes(30).toInstant(ZoneOffset.UTC)))
                .claim("token_type", "access")
                .claim("authorities", List.of("ROLE_USER"))
                .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(jwtSecret)), Jwts.SIG.HS256)
                .compact();
    }
}

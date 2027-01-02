package com.skillherdbe.domain.alarm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.skillherdbe.domain.alarm.dto.RanchInvitationDecidedSseDto.Decision;
import com.skillherdbe.domain.alarm.store.BrowserSseStore;
import com.skillherdbe.domain.ranchinvitation.repository.RanchInvitationDecisionRecipientRow;
import com.skillherdbe.domain.ranchinvitation.service.RanchInvitationQueryService;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter.DataWithMediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class BrowserSsePublishServiceTest {

    @Mock
    private BrowserSseStore browserSseStore;
    @Mock
    private RanchInvitationQueryService invitationQueryService;
    @InjectMocks
    private BrowserSsePublishService publishService;
    @Captor
    private ArgumentCaptor<Supplier<SseEmitter.SseEventBuilder>> eventFactoryCaptor;

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    @DisplayName("새 초대를 받은 회원에게 받은 초대 갱신 이벤트를 보낸다")
    void 초대_생성_이벤트_발행_성공() {
        // when
        publishService.publishRanchInvitationCreatedEvent(7L);

        // then
        JsonNode data = publishedData(7L, "ranch-invitations.changed");
        assertThat(data).isEqualTo(jsonMapper.readTree("""
                {"scope":"received"}
                """));
    }

    @ParameterizedTest
    @CsvSource({"ACCEPTED, 수락", "REFUSED, 거절"})
    @DisplayName("초대 발신자에게 컨트롤러가 지정한 결정과 알림 메시지를 보낸다")
    void 초대_결과_이벤트_발행_성공(Decision decision, String action) {
        // given
        given(invitationQueryService.findDecisionRecipient(41L))
                .willReturn(Optional.of(new RanchInvitationDecisionRecipientRow(8L, 21L, "홍길동", "recipient")));

        // when
        publishService.publishRanchInvitationDecidedEvent(41L, decision);

        // then
        JsonNode data = publishedData(8L, "ranch-invitations.decided");
        assertThat(data).isEqualTo(jsonMapper.readTree("""
                {
                    "invitationId":"41",
                    "ranchId":"21",
                    "decision":"%s",
                    "targetGithubName":"홍길동",
                    "message":"홍길동님이 초대를 %s했습니다."
                }
                """.formatted(decision, action)));
    }

    @Test
    @DisplayName("초대 대상자의 표시 이름이 비어 있으면 GitHub 아이디를 사용한다")
    void 초대_결과_이벤트_GitHub_아이디_표시_성공() {
        // given
        given(invitationQueryService.findDecisionRecipient(41L))
                .willReturn(Optional.of(new RanchInvitationDecisionRecipientRow(8L, 21L, " ", "recipient")));

        // when
        publishService.publishRanchInvitationDecidedEvent(41L, Decision.REFUSED);

        // then
        JsonNode data = publishedData(8L, "ranch-invitations.decided");
        assertThat(data.required("targetGithubName").asString()).isEqualTo("recipient");
        assertThat(data.required("message").asString()).isEqualTo("recipient님이 초대를 거절했습니다.");
    }

    @Test
    @DisplayName("초대가 삭제되어 발신자를 찾을 수 없으면 발행하지 않는다")
    void 초대_결과_조회_실패_초대_삭제() {
        // given
        given(invitationQueryService.findDecisionRecipient(41L)).willReturn(Optional.empty());

        // when
        publishService.publishRanchInvitationDecidedEvent(41L, Decision.ACCEPTED);

        // then
        verifyNoInteractions(browserSseStore);
    }

    private JsonNode publishedData(Long memberId, String eventName) {
        verify(browserSseStore).sendToMember(eq(memberId), eventFactoryCaptor.capture());
        Set<DataWithMediaType> frame = eventFactoryCaptor.getValue().get().build();
        assertThat(frame).extracting(DataWithMediaType::getData)
                .anyMatch(data -> data instanceof String text && text.contains("event:" + eventName + "\n"));
        Object data = frame.stream().filter(part -> MediaType.APPLICATION_JSON.equals(part.getMediaType()))
                .map(DataWithMediaType::getData).findFirst().orElseThrow();
        return jsonMapper.valueToTree(data);
    }
}

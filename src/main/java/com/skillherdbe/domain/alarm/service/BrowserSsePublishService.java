package com.skillherdbe.domain.alarm.service;

import com.skillherdbe.domain.alarm.dto.RanchInvitationDecidedSseDto;
import com.skillherdbe.domain.alarm.dto.RanchInvitationDecidedSseDto.Decision;
import com.skillherdbe.domain.alarm.store.BrowserSseStore;
import com.skillherdbe.domain.ranchinvitation.service.RanchInvitationQueryService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Slf4j
@Service
@RequiredArgsConstructor
public class BrowserSsePublishService {

    private final BrowserSseStore browserSseStore;
    private final RanchInvitationQueryService invitationQueryService;

    /**
     * 커밋된 새 초대의 대상 회원에게 받은 초대 갱신 이벤트를 발행한다.
     * @param targetMemberId 새 초대를 받은 Skillherd 회원 ID
     */
    public void publishRanchInvitationCreatedEvent(Long targetMemberId) {
        log.info("[BrowserSsePublishService] Ranch 초대 생성 이벤트 발행 | publishRanchInvitationCreatedEvent() - START | targetMemberId: {}",
                targetMemberId);

        /* 1. 새 초대를 받은 회원의 연결에 배지와 받은 목록의 갱신을 알린다. */
        try {
            browserSseStore.sendToMember(targetMemberId, () -> SseEmitter.event().name("ranch-invitations.changed")
                    .data(Map.of("scope", "received"), MediaType.APPLICATION_JSON));
        } catch (RuntimeException exception) {
            log.warn("Ranch 초대 생성 이벤트 발행 실패 | targetMemberId: {}", targetMemberId, exception);
        }

        log.info("[BrowserSsePublishService] Ranch 초대 생성 이벤트 발행 | publishRanchInvitationCreatedEvent() - END | targetMemberId: {}",
                targetMemberId);
    }

    /**
     * 커밋된 수락·거절 결과를 해당 초대의 발신자에게 알린다.
     * @param invitationId 최초로 수락 또는 거절한 Ranch 초대 ID
     * @param decision 요청한 API에서 확정된 수락·거절 구분
     */
    public void publishRanchInvitationDecidedEvent(Long invitationId, Decision decision) {
        log.info("[BrowserSsePublishService] Ranch 초대 결과 이벤트 발행 | publishRanchInvitationDecidedEvent() - START | invitationId: {}",
                invitationId);

        /* 1. 커밋된 초대에서 발신자를 확인하고 수락·거절 알림을 전송한다. */
        try {
            invitationQueryService.findDecisionRecipient(invitationId).ifPresent(recipient -> {
                String displayName = StringUtils.hasText(recipient.targetName())
                        ? recipient.targetName() : recipient.targetGithubLogin();
                RanchInvitationDecidedSseDto payload = RanchInvitationDecidedSseDto.create(
                        invitationId, recipient.ranchId(), decision, displayName);
                browserSseStore.sendToMember(recipient.invitedByMemberId(),
                        () -> SseEmitter.event().name("ranch-invitations.decided")
                                .data(payload, MediaType.APPLICATION_JSON));
            });
        } catch (RuntimeException exception) {
            log.warn("Ranch 초대 결과 이벤트 발행 실패 | invitationId: {}", invitationId, exception);
        }

        log.info("[BrowserSsePublishService] Ranch 초대 결과 이벤트 발행 | publishRanchInvitationDecidedEvent() - END | invitationId: {}",
                invitationId);
    }
}

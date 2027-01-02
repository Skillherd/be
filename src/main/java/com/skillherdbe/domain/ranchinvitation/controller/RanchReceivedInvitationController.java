package com.skillherdbe.domain.ranchinvitation.controller;

import com.skillherdbe.domain.alarm.dto.RanchInvitationDecidedSseDto.Decision;
import com.skillherdbe.domain.alarm.service.BrowserSsePublishService;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationAcceptResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationDecisionReqDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationRefuseResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationUnreadCountResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationWatchResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchReceivedInvitationResDto;
import com.skillherdbe.domain.ranchinvitation.service.RanchInvitationDecisionResult;
import com.skillherdbe.domain.ranchinvitation.service.RanchInvitationQueryService;
import com.skillherdbe.domain.ranchinvitation.service.RanchInvitationWriteService;
import com.skillherdbe.global.response.GlobalResponse;
import com.skillherdbe.global.response.GlobalSliceResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class RanchReceivedInvitationController implements RanchReceivedInvitationControllerDocs {

    private final RanchInvitationQueryService invitationQueryService;
    private final RanchInvitationWriteService invitationWriteService;
    private final BrowserSsePublishService browserSsePublishService;

    @Override
    public ResponseEntity<GlobalResponse<GlobalSliceResponse<RanchReceivedInvitationResDto>>> listReceivedInvitations(
            Long memberId, int page, int size
    ) {
        return ResponseEntity.ok(GlobalResponse.success(invitationQueryService.listReceivedInvitations(memberId, page, size)));
    }

    @Override
    public ResponseEntity<GlobalResponse<RanchInvitationUnreadCountResDto>> getUnreadInvitationCount(Long memberId) {
        return ResponseEntity.ok(GlobalResponse.success(invitationQueryService.getUnreadInvitationCount(memberId)));
    }

    @Override
    public ResponseEntity<GlobalResponse<RanchInvitationWatchResDto>> watchInvitation(Long memberId, Long invitationId) {
        return ResponseEntity.ok(GlobalResponse.success(invitationWriteService.watchInvitation(memberId, invitationId)));
    }

    @Override
    public ResponseEntity<GlobalResponse<RanchInvitationAcceptResDto>> acceptInvitation(
            Long memberId, RanchInvitationDecisionReqDto request
    ) {
        RanchInvitationDecisionResult<RanchInvitationAcceptResDto> result =
                invitationWriteService.acceptInvitation(memberId, request.invitationId());
        if (result.stateChanged()) {
            browserSsePublishService.publishRanchInvitationDecidedEvent(result.response().invitationId(), Decision.ACCEPTED);
        }
        return ResponseEntity.ok(GlobalResponse.success(result.response()));
    }

    @Override
    public ResponseEntity<GlobalResponse<RanchInvitationRefuseResDto>> refuseInvitation(
            Long memberId, RanchInvitationDecisionReqDto request
    ) {
        RanchInvitationDecisionResult<RanchInvitationRefuseResDto> result =
                invitationWriteService.refuseInvitation(memberId, request.invitationId());
        if (result.stateChanged()) {
            browserSsePublishService.publishRanchInvitationDecidedEvent(result.response().invitationId(), Decision.REFUSED);
        }
        return ResponseEntity.ok(GlobalResponse.success(result.response()));
    }
}

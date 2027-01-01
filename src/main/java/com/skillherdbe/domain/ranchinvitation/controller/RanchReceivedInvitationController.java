package com.skillherdbe.domain.ranchinvitation.controller;

import com.skillherdbe.domain.ranchinvitation.dto.RanchReceivedInvitationResDto;
import com.skillherdbe.domain.ranchinvitation.service.RanchInvitationQueryService;
import com.skillherdbe.global.response.GlobalResponse;
import com.skillherdbe.global.response.GlobalSliceResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class RanchReceivedInvitationController implements RanchReceivedInvitationControllerDocs {

    private final RanchInvitationQueryService invitationQueryService;

    @Override
    public ResponseEntity<GlobalResponse<GlobalSliceResponse<RanchReceivedInvitationResDto>>> listReceivedInvitations(
            Long memberId, int page, int size
    ) {
        return ResponseEntity.ok(GlobalResponse.success(invitationQueryService.listReceivedInvitations(memberId, page, size)));
    }
}

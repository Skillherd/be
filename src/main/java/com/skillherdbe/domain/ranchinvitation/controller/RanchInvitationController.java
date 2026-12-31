package com.skillherdbe.domain.ranchinvitation.controller;

import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationCreateReqDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationCreateResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInviteCandidatesResDto;
import com.skillherdbe.domain.ranchinvitation.service.RanchInvitationQueryService;
import com.skillherdbe.domain.ranchinvitation.service.RanchInvitationWriteService;
import com.skillherdbe.global.response.GlobalResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class RanchInvitationController implements RanchInvitationControllerDocs {

    private final RanchInvitationQueryService invitationQueryService;
    private final RanchInvitationWriteService invitationWriteService;

    @Override
    public ResponseEntity<GlobalResponse<RanchInvitationCreateResDto>> createInvitation(
            Long requesterId, Long ranchId, RanchInvitationCreateReqDto request
    ) {
        RanchInvitationCreateResDto result = invitationWriteService.createInvitation(requesterId, ranchId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(GlobalResponse.success(HttpStatus.CREATED.value(), "요청을 처리했습니다.", result));
    }

    @Override
    public ResponseEntity<GlobalResponse<RanchInviteCandidatesResDto>> searchInviteCandidates(
            Long requesterId, Long ranchId, String githubLogin
    ) {
        RanchInviteCandidatesResDto result = invitationQueryService.searchInviteCandidates(requesterId, ranchId,
                githubLogin);
        return ResponseEntity.ok(GlobalResponse.success(result));
    }
}

package com.skillherdbe.domain.member.controller;

import com.skillherdbe.domain.member.dto.MemberProfileResDto;
import com.skillherdbe.domain.member.service.MemberService;
import com.skillherdbe.global.response.GlobalResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class MemberController implements MemberControllerDocs {

    private final MemberService memberService;

    @Override
    public ResponseEntity<GlobalResponse<MemberProfileResDto>> getCurrentMember(Long memberId) {
        return ResponseEntity.ok(GlobalResponse.success(memberService.getCurrentMember(memberId)));
    }
}

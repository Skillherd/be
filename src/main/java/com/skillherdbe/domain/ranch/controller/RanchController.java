package com.skillherdbe.domain.ranch.controller;

import com.skillherdbe.domain.ranch.dto.RanchCreateReqDto;
import com.skillherdbe.domain.ranch.dto.RanchCreateResDto;
import com.skillherdbe.domain.ranch.dto.RanchDetailResDto;
import com.skillherdbe.domain.ranch.dto.RanchListItemResDto;
import com.skillherdbe.domain.ranch.dto.RanchMemberRoleResDto;
import com.skillherdbe.domain.ranch.dto.RanchMemberRoleUpdateReqDto;
import com.skillherdbe.domain.ranch.dto.RanchMembersResDto;
import com.skillherdbe.domain.ranch.dto.RanchUpdateReqDto;
import com.skillherdbe.domain.ranch.dto.RanchUpdateResDto;
import com.skillherdbe.domain.ranch.service.RanchService;
import com.skillherdbe.global.response.GlobalCursorSliceResponse;
import com.skillherdbe.global.response.GlobalResponse;
import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class RanchController implements RanchControllerDocs {

    private static final URI RANCH_LIST_LOCATION = URI.create("/api/v1/ranches");

    private final RanchService ranchService;

    @Override
    public ResponseEntity<GlobalResponse<RanchCreateResDto>> createRanch(Long memberId, RanchCreateReqDto request) {
        RanchCreateResDto result = ranchService.createRanch(memberId, request);
        return ResponseEntity.created(RANCH_LIST_LOCATION)
                .body(GlobalResponse.success(HttpStatus.CREATED.value(), "요청을 처리했습니다.", result));
    }

    @Override
    public ResponseEntity<GlobalResponse<GlobalCursorSliceResponse<RanchListItemResDto>>> listRanches(
            Long memberId, String cursor, int size) {
        return ResponseEntity.ok(GlobalResponse.success(ranchService.listRanches(memberId, cursor, size)));
    }

    @Override
    public ResponseEntity<GlobalResponse<RanchDetailResDto>> getRanchDetail(Long memberId, Long ranchId) {
        return ResponseEntity.ok(GlobalResponse.success(ranchService.getRanchDetail(memberId, ranchId)));
    }

    @Override
    public ResponseEntity<GlobalResponse<RanchUpdateResDto>> updateRanch(
            Long memberId, Long ranchId, RanchUpdateReqDto request) {
        return ResponseEntity.ok(GlobalResponse.success(ranchService.updateRanch(memberId, ranchId, request)));
    }

    @Override
    public ResponseEntity<Void> deleteRanch(Long memberId, Long ranchId) {
        ranchService.deleteRanch(memberId, ranchId);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<GlobalResponse<RanchMembersResDto>> listRanchMembers(Long requesterId, Long ranchId) {
        return ResponseEntity.ok(GlobalResponse.success(ranchService.listRanchMembers(requesterId, ranchId)));
    }

    @Override
    public ResponseEntity<Void> removeRanchMember(Long requesterId, Long ranchId, Long targetMemberId) {
        ranchService.removeRanchMember(requesterId, ranchId, targetMemberId);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<GlobalResponse<RanchMemberRoleResDto>> updateRanchMemberRole(
            Long requesterId, Long ranchId, Long targetMemberId, RanchMemberRoleUpdateReqDto request) {
        RanchMemberRoleResDto result = ranchService.updateRanchMemberRole(requesterId, ranchId, targetMemberId, request);
        return ResponseEntity.ok(GlobalResponse.success(result));
    }
}

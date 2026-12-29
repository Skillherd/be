package com.skillherdbe.domain.ranch.controller;

import com.skillherdbe.domain.ranch.dto.RanchCreateReqDto;
import com.skillherdbe.domain.ranch.dto.RanchCreateResDto;
import com.skillherdbe.domain.ranch.dto.RanchListItemResDto;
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
}

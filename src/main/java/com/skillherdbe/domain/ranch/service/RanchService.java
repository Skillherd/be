package com.skillherdbe.domain.ranch.service;

import com.skillherdbe.domain.ranch.dto.RanchCreateReqDto;
import com.skillherdbe.domain.ranch.dto.RanchCreateResDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class RanchService {

    private final RanchcreateService ranchcreateService;

    /**
     * 회원의 Ranch 생성 요청을 처리한다.
     * @param memberId 인증된 Skillherd 회원 ID
     * @param request Ranch 이름, 설명, GitHub 저장소 ID
     * @return 생성된 Ranch와 생성자의 역할
     */
    public RanchCreateResDto createRanch(Long memberId, RanchCreateReqDto request) {
        log.info("[RanchService] Ranch 생성 | createRanch() - START");
        RanchCreateResDto result = ranchcreateService.createRanch(memberId, request);
        log.info("[RanchService] Ranch 생성 | createRanch() - END | ranchId: {}", result.ranchId());
        return result;
    }
}

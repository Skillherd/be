package com.skillherdbe.domain.ranch.service;

import com.skillherdbe.domain.ranch.dto.RanchCreateReqDto;
import com.skillherdbe.domain.ranch.dto.RanchCreateResDto;
import com.skillherdbe.domain.ranch.dto.RanchDetailResDto;
import com.skillherdbe.domain.ranch.dto.RanchListItemResDto;
import com.skillherdbe.domain.ranch.dto.RanchMemberRoleResDto;
import com.skillherdbe.domain.ranch.dto.RanchMemberRoleUpdateReqDto;
import com.skillherdbe.domain.ranch.dto.RanchMembersResDto;
import com.skillherdbe.domain.ranch.dto.RanchUpdateReqDto;
import com.skillherdbe.domain.ranch.dto.RanchUpdateResDto;
import com.skillherdbe.global.response.GlobalCursorSliceResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class RanchService {
    private final RanchcreateService ranchcreateService;
    private final RanchQueryService ranchQueryService;
    private final RanchWriteService ranchWriteService;

    /**
     * 회원의 Ranch 생성 요청을 처리한다.
     * @param memberId 인증된 Skillherd 회원 ID
     * @param request Ranch 이름, 설명, GitHub 저장소 ID
     * @return 생성된 Ranch와 생성자의 역할
     */
    public RanchCreateResDto createRanch(Long memberId, RanchCreateReqDto request) {
        RanchCreateResDto result = ranchcreateService.createRanch(memberId, request);
        return result;
    }

    /**
     * 회원이 참여 중인 Ranch를 커서 위치부터 조회한다.
     * @param memberId 인증된 Skillherd 회원 ID
     * @param cursor 조회 시작 위치를 담은 커서, 첫 조회는 null
     * @param size 조회할 최대 항목 수
     * @return Ranch 목록, 전체 참여 건수와 다음 조회 커서
     */
    public GlobalCursorSliceResponse<RanchListItemResDto> listRanches(Long memberId, String cursor, int size) {
        return ranchQueryService.listRanches(memberId, cursor, size);
    }

    /**
     * 회원의 Ranch 상세 조회 요청을 처리한다.
     * @param memberId 인증된 Skillherd 회원 ID
     * @param ranchId 조회할 Ranch ID
     * @return Ranch 상세 응답
     */
    public RanchDetailResDto getRanchDetail(Long memberId, Long ranchId) {
        return ranchQueryService.getRanchDetail(memberId, ranchId);
    }

    /**
     * OWNER의 Ranch 이름 수정 요청을 처리한다.
     * @param memberId 인증된 Skillherd 회원 ID
     * @param ranchId 수정할 Ranch ID
     * @param request 변경할 Ranch 이름
     * @return Ranch 수정 응답
     */
    public RanchUpdateResDto updateRanch(Long memberId, Long ranchId, RanchUpdateReqDto request) {
        return ranchWriteService.updateRanch(memberId, ranchId, request);
    }

    /**
     * OWNER의 Ranch 삭제 요청을 처리한다.
     * @param memberId 인증된 Skillherd 회원 ID
     * @param ranchId 삭제할 Ranch ID
     */
    public void deleteRanch(Long memberId, Long ranchId) {
        ranchWriteService.deleteRanch(memberId, ranchId);
    }

    /**
     * 참여 중인 Ranch의 팀원 목록 조회 요청을 처리한다.
     * @param requesterId 인증된 Skillherd 회원 ID
     * @param ranchId 조회할 Ranch ID
     * @return Ranch 팀원 목록
     */
    public RanchMembersResDto listRanchMembers(Long requesterId, Long ranchId) {
        return ranchQueryService.listRanchMembers(requesterId, ranchId);
    }

    /**
     * OWNER의 Ranch 팀원 제외 요청을 처리한다.
     * @param requesterId 인증된 Skillherd 회원 ID
     * @param ranchId 대상 Ranch ID
     * @param targetMemberId 제외할 Skillherd 회원 ID
     */
    public void removeRanchMember(Long requesterId, Long ranchId, Long targetMemberId) {
        ranchWriteService.removeRanchMember(requesterId, ranchId, targetMemberId);
    }

    /**
     * OWNER의 Ranch 팀원 권한 변경 요청을 처리한다.
     * @param requesterId 인증된 Skillherd 회원 ID
     * @param ranchId 대상 Ranch ID
     * @param targetMemberId 권한을 변경할 Skillherd 회원 ID
     * @param request 부여할 역할
     * @return 팀원의 현재 역할
     */
    public RanchMemberRoleResDto updateRanchMemberRole(
            Long requesterId, Long ranchId, Long targetMemberId, RanchMemberRoleUpdateReqDto request) {
        return ranchWriteService.updateRanchMemberRole(requesterId, ranchId, targetMemberId, request);
    }
}

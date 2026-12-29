package com.skillherdbe.domain.ranch.service;

import com.skillherdbe.domain.github.service.GithubRepositoryService;
import com.skillherdbe.domain.ranch.dto.RanchDetailResDto;
import com.skillherdbe.domain.ranch.dto.RanchListItemResDto;
import com.skillherdbe.domain.ranch.dto.RanchMembersResDto;
import com.skillherdbe.domain.ranch.mapper.RanchMapper;
import com.skillherdbe.domain.ranch.repository.MemberRanchReadRepository;
import com.skillherdbe.domain.ranch.repository.RanchDetailRow;
import com.skillherdbe.domain.ranch.repository.RanchListRow;
import com.skillherdbe.domain.ranch.repository.RanchMemberRow;
import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import com.skillherdbe.global.response.GlobalCursorSliceResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class RanchQueryService {

    private final MemberRanchReadRepository memberRanchReadRepository;
    private final RanchMapper ranchMapper;
    private final GithubRepositoryService githubRepositoryService;

    /**
     * 회원이 참여 중인 Ranch를 커서 위치부터 조회한다.
     * @param memberId 인증된 Skillherd 회원 ID
     * @param cursor 조회 시작 위치를 담은 커서, 첫 조회는 null
     * @param size 조회할 최대 항목 수
     * @return Ranch 목록, 전체 참여 건수와 다음 조회 커서
     */
    @Transactional(readOnly = true)
    public GlobalCursorSliceResponse<RanchListItemResDto> listRanches(Long memberId, String cursor, int size) {
        log.info("[RanchQueryService] Ranch 목록 조회 | listRanches() - START | size: {}", size);

        long offset = GlobalCursorSliceResponse.parseOffset(cursor);
        GlobalCursorSliceResponse<RanchListItemResDto> result = findRanchPage(memberId, size, offset);

        log.info("[RanchQueryService] Ranch 목록 조회 | listRanches() - END | contentSize: {}, totalCount: {}",
                result.content().size(), result.totalCount());
        return result;
    }

    /**
     * 참여 중인 Ranch의 상세 정보와 GitHub App 연결 상태를 조회한다.
     * @param memberId 인증된 Skillherd 회원 ID
     * @param ranchId 조회할 Ranch ID
     * @return Ranch 상세 정보와 팀원 목록
     */
    public RanchDetailResDto getRanchDetail(Long memberId, Long ranchId) {
        log.info("[RanchQueryService] Ranch 상세 조회 | getRanchDetail() - START | ranchId: {}", ranchId);

        // 1. 멤버십으로 조회 가능한 Ranch와 팀원을 함께 조회한다.
        List<RanchDetailRow> rows = memberRanchReadRepository.findDetailForMember(memberId, ranchId);
        if (rows.isEmpty()) {
            throw new CustomException(CommonErrorCode.NOT_FOUND);
        }
        // TODO: Skill, Skill Inspection 관련 필드값을 조회하여 같이 반환한다. 해당 도메인들이 완성되었을 경우 조회 조건이 복잡해지므로 QueryDSL을 도입한다.

        // 2. GitHub App 설치 범위에서 저장소 접근을 확인한 뒤 응답을 구성한다.
        boolean connected = githubRepositoryService.isRepositoryConnected(rows.getFirst().githubRepositoryId());
        RanchDetailResDto result = ranchMapper.toDetailResDto(rows, connected);
        log.info("[RanchQueryService] Ranch 상세 조회 | getRanchDetail() - END | ranchId: {}", ranchId);
        return result;
    }

    /**
     * 요청 회원이 참여 중인 Ranch의 팀원을 조회한다.
     * @param requesterId 인증된 Skillherd 회원 ID
     * @param ranchId 조회할 Ranch ID
     * @return Ranch 팀원 목록
     */
    @Transactional(readOnly = true)
    public RanchMembersResDto listRanchMembers(Long requesterId, Long ranchId) {
        log.info("[RanchQueryService] Ranch 팀원 목록 조회 | listRanchMembers() - START | ranchId: {}", ranchId);

        List<RanchMemberRow> rows = memberRanchReadRepository.findMembersForMember(requesterId, ranchId);
        if (rows.isEmpty()) {
            throw new CustomException(CommonErrorCode.NOT_FOUND);
        }
        RanchMembersResDto result = ranchMapper.toMembersResDto(rows);

        log.info("[RanchQueryService] Ranch 팀원 목록 조회 | listRanchMembers() - END | memberCount: {}",
                result.members().size());
        return result;
    }

    /**
     * DB에서 페이징한 Ranch 목록과 전체 건수로 커서 응답을 구성한다.
     * @param memberId 인증된 Skillherd 회원 ID
     * @param size 응답에 포함할 최대 항목 수
     * @param offset 건너뛸 항목 수
     * @return 현재 구간의 항목, 전체 건수와 다음 커서
     */
    private GlobalCursorSliceResponse<RanchListItemResDto> findRanchPage(long memberId, int size, long offset) {
        log.debug("[RanchQueryService] Ranch 조회 구간 계산 | findRanchPage() - START | offset: {}", offset);

        /*
         * 1. DB에서 요청 구간과 전체 건수를 함께 읽는다.
         *    빈 구간에는 전체 건수만 담긴 행이 반환된다.
         */
        long lastRowNumber = offset + Math.min(size, Long.MAX_VALUE - offset);
        List<RanchListRow> rows = memberRanchReadRepository.findRanchPage(memberId, offset, lastRowNumber);
        long totalCount = rows.getFirst().totalCount();
        List<RanchListItemResDto> content = rows.stream()
                .filter(row -> row.ranchId() != null)
                .map(ranchMapper::toListItemResDto)
                .toList();

        /*
         * 2. 다음 항목이 있으면 현재 위치와 반환 건수로 다음 커서를 만든다.
         */
        long nextOffset = offset + content.size();
        String nextCursor = nextOffset < totalCount ? Long.toString(nextOffset) : null;
        GlobalCursorSliceResponse<RanchListItemResDto> result =
                GlobalCursorSliceResponse.of(content, size, nextCursor, totalCount);

        log.debug("[RanchQueryService] Ranch 조회 구간 계산 | findRanchPage() - END | contentSize: {}", content.size());
        return result;
    }
}

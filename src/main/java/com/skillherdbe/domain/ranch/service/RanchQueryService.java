package com.skillherdbe.domain.ranch.service;

import com.skillherdbe.domain.ranch.dto.RanchListItemResDto;
import com.skillherdbe.domain.ranch.mapper.RanchMapper;
import com.skillherdbe.domain.ranch.repository.MemberRanchReadRepository;
import com.skillherdbe.domain.ranch.repository.RanchListRow;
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

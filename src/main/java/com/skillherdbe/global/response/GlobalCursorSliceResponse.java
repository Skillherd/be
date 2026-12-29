package com.skillherdbe.global.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import java.util.regex.Pattern;

import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import lombok.Builder;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Builder
public record GlobalCursorSliceResponse<T>(
        List<T> content,
        int size,
        boolean hasNext,
        @JsonInclude(JsonInclude.Include.ALWAYS) String nextCursor,
        long totalCount
) {

    private static final Pattern OFFSET_CURSOR = Pattern.compile("[0-9]{1,19}");

    public GlobalCursorSliceResponse {
        content = List.copyOf(content);
    }

    public static <T> GlobalCursorSliceResponse<T> of(List<T> content, int size, String nextCursor, long totalCount) {
        return new GlobalCursorSliceResponse<>(content, size, nextCursor != null, nextCursor, totalCount);
    }

    /**
     * 커서의 10진수 조회 위치를 검증하고 변환한다.
     * @param cursor 요청 커서, 첫 조회는 null
     * @return 조회에서 건너뛸 항목 수
     */
    public static long parseOffset(String cursor) {
        log.debug("[GlobalCursorSliceResponse] Ranch 커서 변환 | parseOffset() - START");

        long offset = 0;
        if (cursor != null) {
            if (!OFFSET_CURSOR.matcher(cursor).matches()) {
                throw new CustomException(CommonErrorCode.INVALID_REQUEST);
            }
            try {
                offset = Long.parseLong(cursor);
            } catch (NumberFormatException exception) {
                throw new CustomException(CommonErrorCode.INVALID_REQUEST);
            }
        }

        log.debug("[GlobalCursorSliceResponse] Ranch 커서 변환 | parseOffset() - END | offset: {}", offset);
        return offset;
    }
}

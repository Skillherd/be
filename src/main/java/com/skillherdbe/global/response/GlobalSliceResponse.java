package com.skillherdbe.global.response;

import java.util.List;
import java.util.function.Function;
import lombok.Builder;
import org.springframework.data.domain.Slice;

@Builder
public record GlobalSliceResponse<T>(
        List<T> content,
        int page,
        int size,
        boolean hasNext
) {

    public GlobalSliceResponse {
        content = List.copyOf(content);
    }

    public static <T> GlobalSliceResponse<T> of(Slice<T> slice) {
        return new GlobalSliceResponse<>(
                slice.getContent(), slice.getNumber() + 1, slice.getSize(), slice.hasNext());
    }

    public static <T, R> GlobalSliceResponse<R> of(Slice<T> slice, Function<? super T, ? extends R> mapper) {
        Slice<R> mappedSlice = slice.map(mapper);
        return of(mappedSlice);
    }
}

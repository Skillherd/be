package com.skillherdbe.global.response;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.SliceImpl;

class GlobalSliceResponseTest {

    @Test
    @DisplayName("Slice를 1부터 시작하는 페이지와 다음 페이지 여부로 전달한다")
    void 슬라이스_응답_변환_성공() {
        // given
        Slice<String> slice = new SliceImpl<>(List.of("one", "two"), PageRequest.of(0, 2), true);

        // when
        GlobalSliceResponse<String> response = GlobalSliceResponse.of(slice);

        // then
        assertThat(response.content()).containsExactly("one", "two");
        assertThat(response.page()).isEqualTo(1);
        assertThat(response.size()).isEqualTo(2);
        assertThat(response.hasNext()).isTrue();
    }
}

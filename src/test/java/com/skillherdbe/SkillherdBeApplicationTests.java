package com.skillherdbe;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class SkillherdBeApplicationTests {

    @Test
    @DisplayName("외부 DB와 GitHub 연결 없이 공통 설정을 초기화한다")
    void 공통_설정으로_컨텍스트_초기화_성공() {
    }

}

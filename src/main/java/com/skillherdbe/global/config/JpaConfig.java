package com.skillherdbe.global.config;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

@Configuration(proxyBeanMethods = false) // proxyBeanMethods = false : @Bean 메서드 호출을 관리하는 프록시를 생성하지 않음(Bean 메서드끼리 직접 호출하지 않는 구성에 적합함)
@EnableJpaAuditing(dateTimeProviderRef = "auditingDateTimeProvider") // JPA의 생성, 수정 정보 자동 기록 기능 활성화 어노테이션
@EntityScan("com.skillherdbe.domain")
public class JpaConfig {

    @Bean
    public DateTimeProvider auditingDateTimeProvider() {
        return () -> Optional.of(LocalDateTime.now(ZoneOffset.UTC));
    }
}

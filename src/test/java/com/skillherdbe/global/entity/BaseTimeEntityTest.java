package com.skillherdbe.global.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.skillherdbe.global.config.JpaConfig;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Import;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@DataJpaTest
@ActiveProfiles("test")
@Import(JpaConfig.class)
@EntityScan(basePackageClasses = BaseTimeEntityTest.class)
class BaseTimeEntityTest {

    @PersistenceContext
    private EntityManager entityManager;

    @MockitoBean(name = "auditingDateTimeProvider")
    private DateTimeProvider dateTimeProvider;

    @Test
    @DisplayName("저장과 수정 시각이 자동 기록되고 생성 시각은 유지된다")
    void 생성_수정_시각_자동_기록_성공() {
        // given
        LocalDateTime createdAt = LocalDateTime.parse("2026-01-01T00:00:00");
        LocalDateTime updatedAt = createdAt.plusSeconds(60);
        given(dateTimeProvider.getNow()).willReturn(Optional.of(createdAt));
        AuditedEntity entity = new AuditedEntity("before");

        // when
        entityManager.persist(entity);
        entityManager.flush();
        assertThat(entity.getCreatedAt()).isEqualTo(createdAt);
        assertThat(entity.getUpdatedAt()).isEqualTo(createdAt);
        given(dateTimeProvider.getNow()).willReturn(Optional.of(updatedAt));
        entity.name = "after";
        entityManager.flush();
        entityManager.clear();
        AuditedEntity saved = entityManager.find(AuditedEntity.class, entity.id);

        // then
        assertThat(saved.getCreatedAt()).isEqualTo(createdAt);
        assertThat(saved.getUpdatedAt()).isEqualTo(updatedAt);
    }

    @Entity(name = "AuditedTestEntity")
    @Table(name = "audited_test_records")
    static class AuditedEntity extends BaseTimeEntity {

        @Id
        @GeneratedValue
        private Long id;

        private String name;

        protected AuditedEntity() {
        }

        AuditedEntity(String name) {
            this.name = name;
        }
    }
}

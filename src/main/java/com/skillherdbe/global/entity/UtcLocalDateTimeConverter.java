package com.skillherdbe.global.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

/**
 * DB의 TIMESTAMP WITH TIME ZONE 포함 시각을 엔티티에서 UTC 기준 LocalDateTime으로 사용한다.
 */
@Converter
public class UtcLocalDateTimeConverter implements AttributeConverter<LocalDateTime, OffsetDateTime> {

    /**
     * 현재 시각을 UTC로 변환하고 DB의 마이크로초 정밀도에 맞춰 절삭한다.
     * @param clock 현재 시각을 제공하는 시계
     * @return UTC 기준 현재 시각
     */
    public static LocalDateTime nowTruncatedToMicros(Clock clock) {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }

    @Override
    public OffsetDateTime convertToDatabaseColumn(LocalDateTime dateTime) {
        return dateTime == null ? null : dateTime.atOffset(ZoneOffset.UTC);
    }

    @Override
    public LocalDateTime convertToEntityAttribute(OffsetDateTime dateTime) {
        return dateTime == null ? null : dateTime.withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }
}

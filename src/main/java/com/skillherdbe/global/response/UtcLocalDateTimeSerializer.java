package com.skillherdbe.global.response;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

/**
 * UTC 기준 LocalDateTime을 API 계약의 ISO 8601 시각 문자열로 직렬화한다.
 */
public final class UtcLocalDateTimeSerializer extends ValueSerializer<LocalDateTime> {

    @Override
    public void serialize(LocalDateTime value, JsonGenerator generator, SerializationContext context) {
        generator.writeString(DateTimeFormatter.ISO_INSTANT.format(value.atOffset(ZoneOffset.UTC)));
    }
}

package com.skillherdbe.domain.ranch.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

public record RanchUpdateReqDto(
        @NotBlank @Size(max = 100) @JsonDeserialize(using = RanchUpdateReqDto.NameDeserializer.class) String name
) {
    public RanchUpdateReqDto {
        if (name != null) {
            name = name.strip();
        }
    }

    static final class NameDeserializer extends ValueDeserializer<String> {

        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return context.reportInputMismatch(String.class, "name은 문자열이어야 합니다.");
            }
            return parser.getString();
        }
    }
}

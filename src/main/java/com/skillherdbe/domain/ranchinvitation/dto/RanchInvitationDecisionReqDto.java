package com.skillherdbe.domain.ranchinvitation.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

public record RanchInvitationDecisionReqDto(
        @NotNull @Positive @JsonDeserialize(using = InvitationIdDeserializer.class) Long invitationId
) {
    static final class InvitationIdDeserializer extends ValueDeserializer<Long> {

        @Override
        public Long deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
                return context.reportInputMismatch(Long.class, "invitationId는 정수여야 합니다.");
            }
            return parser.getLongValue();
        }
    }
}

package com.skillherdbe.domain.ranchinvitation.dto;

import com.skillherdbe.domain.ranch.dto.RanchRoleDeserializer;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

public record RanchInvitationCreateReqDto(
        @NotNull @JsonDeserialize(using = RanchRoleDeserializer.class) RanchRole role,
        @NotNull @Positive @JsonDeserialize(using = TargetMemberIdDeserializer.class) Long targetMemberId
) {
    static final class TargetMemberIdDeserializer extends ValueDeserializer<Long> {

        @Override
        public Long deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
                return context.reportInputMismatch(Long.class, "targetMemberId는 정수여야 합니다.");
            }
            return parser.getLongValue();
        }
    }
}

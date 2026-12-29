package com.skillherdbe.domain.ranch.dto;

import com.skillherdbe.domain.ranch.entity.RanchRole;
import jakarta.validation.constraints.NotNull;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

public record RanchMemberRoleUpdateReqDto(
        @NotNull @JsonDeserialize(using = RanchMemberRoleUpdateReqDto.RoleDeserializer.class) RanchRole role
) {
    static final class RoleDeserializer extends ValueDeserializer<RanchRole> {

        @Override
        public RanchRole deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return context.reportInputMismatch(RanchRole.class, "role은 OWNER 또는 MEMBER 문자열이어야 합니다.");
            }
            return switch (parser.getString()) {
                case "OWNER" -> RanchRole.OWNER;
                case "MEMBER" -> RanchRole.MEMBER;
                default -> context.reportInputMismatch(RanchRole.class, "role은 OWNER 또는 MEMBER여야 합니다.");
            };
        }
    }
}

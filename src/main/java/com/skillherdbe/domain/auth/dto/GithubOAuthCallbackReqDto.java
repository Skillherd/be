package com.skillherdbe.domain.auth.dto;

import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import java.util.List;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;

public record GithubOAuthCallbackReqDto(String state, String code, String error) {

    public static GithubOAuthCallbackReqDto from(MultiValueMap<String, String> query) {
        String state = readSingleValue(query, "state");
        String code = readSingleValue(query, "code");
        String error = readSingleValue(query, "error");
        if (state == null || (code == null && error == null) || (code != null && error != null)) {
            throw new CustomException(CommonErrorCode.INVALID_REQUEST);
        }
        return new GithubOAuthCallbackReqDto(state, code, error);
    }

    private static String readSingleValue(MultiValueMap<String, String> query, String key) {
        List<String> values = query.get(key);
        if (values == null) {
            return null;
        }
        if (values.size() != 1 || !StringUtils.hasText(values.getFirst())) {
            throw new CustomException(CommonErrorCode.INVALID_REQUEST);
        }
        return values.getFirst();
    }
}

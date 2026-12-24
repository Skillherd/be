package com.skillherdbe.domain.auth.config;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.Assert;

@ConfigurationProperties("app.auth.github")
public record GithubOAuthProperties(URI successRedirectUri, Duration attemptTtl) {

    public GithubOAuthProperties {
        Assert.notNull(successRedirectUri, "GITHUB_LOGIN_SUCCESS_URI가 필요합니다.");
        Assert.isTrue(isHttpUri(successRedirectUri), "GITHUB_LOGIN_SUCCESS_URI는 절대 HTTP(S) 주소여야 합니다.");
        Assert.notNull(attemptTtl, "GitHub 로그인 시도 유효기간이 필요합니다.");
        Assert.isTrue(attemptTtl.compareTo(Duration.ZERO) > 0, "GitHub 로그인 시도 유효기간은 양수여야 합니다.");
    }

    static boolean isHttpUri(URI uri) {
        return uri.getHost() != null && uri.getUserInfo() == null
                && ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()));
    }
}

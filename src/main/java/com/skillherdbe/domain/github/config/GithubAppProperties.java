package com.skillherdbe.domain.github.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("github-app")
public record GithubAppProperties(String clientId, String privateKey) {

    @Override
    public String toString() {
        return "GithubAppProperties";
    }
}

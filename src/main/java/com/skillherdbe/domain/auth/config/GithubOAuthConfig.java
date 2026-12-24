package com.skillherdbe.domain.auth.config;

import com.skillherdbe.domain.auth.oauth.GithubOAuthClient;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.util.Set;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.ServletListenerRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers;
import org.springframework.util.Assert;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HttpSessionMutexListener;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(GithubOAuthProperties.class)
public class GithubOAuthConfig {

    public static final String GITHUB_REGISTRATION_ID = "github";

    @Bean
    public Clock authClock() {
        return Clock.systemUTC();
    }

    @Bean
    public DefaultOAuth2AuthorizationRequestResolver githubAuthorizationRequestResolver(
            ClientRegistrationRepository clientRegistrations
    ) {
        DefaultOAuth2AuthorizationRequestResolver resolver =
                new DefaultOAuth2AuthorizationRequestResolver(clientRegistrations, "/api/v1/auth");
        resolver.setAuthorizationRequestCustomizer(
                OAuth2AuthorizationRequestCustomizers.withPkce().andThen(builder -> builder.scopes(Set.of())));
        return resolver;
    }

    @Bean
    public GithubOAuthClient githubOAuthClient(ClientRegistrationRepository clientRegistrations) {
        ClientRegistration registration = clientRegistrations.findByRegistrationId(GITHUB_REGISTRATION_ID);
        Assert.notNull(registration, "GitHub OAuth 클라이언트 등록이 필요합니다.");
        URI callbackUri = URI.create(registration.getRedirectUri());
        Assert.isTrue(GithubOAuthProperties.isHttpUri(callbackUri)
                        && callbackUri.getRawQuery() == null && callbackUri.getRawFragment() == null,
                "GITHUB_REDIRECT_URI는 쿼리와 프래그먼트가 없는 절대 HTTP(S) 주소여야 합니다.");

        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(5));
        RestClient restClient = RestClient.builder().requestFactory(requestFactory).build();
        return new GithubOAuthClient(restClient, registration);
    }

    @Bean
    public ServletListenerRegistrationBean<HttpSessionMutexListener> githubOAuthSessionMutexListener() {
        return new ServletListenerRegistrationBean<>(new HttpSessionMutexListener());
    }
}

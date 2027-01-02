package com.skillherdbe.global.config;

import com.skillherdbe.global.security.JwtAccessDeniedHandler;
import com.skillherdbe.global.security.JwtAuthenticationEntryPoint;
import com.skillherdbe.global.security.JwtAuthenticationFilter;
import com.skillherdbe.global.security.JwtProvider;
import jakarta.servlet.DispatcherType;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtProvider jwtProvider,
            JwtAuthenticationEntryPoint authenticationEntryPoint,
            JwtAccessDeniedHandler accessDeniedHandler,
            UrlBasedCorsConfigurationSource corsConfigurationSource,
            CookieCsrfTokenRepository exchangeCsrfTokenRepository
    ) throws Exception {
        JwtAuthenticationFilter jwtAuthenticationFilter =
                new JwtAuthenticationFilter(jwtProvider, authenticationEntryPoint);
        RequestMatcher exchangeRequest =
                PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/v1/auth/exchange");
        RequestMatcher sseRequest = PathPatternRequestMatcher.withDefaults()
                .matcher(HttpMethod.GET, "/api/v1/ranch-invitations/events");
        RequestMatcher authenticatedSseDispatch = request -> request.getDispatcherType() == DispatcherType.ASYNC
                && request.getAttribute(JwtAuthenticationFilter.ACCESS_TOKEN_EXPIRES_AT_ATTRIBUTE) instanceof Instant
                && sseRequest.matches(request);

        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                // 교환 요청에서만 프론트가 쿠키에서 읽어 보낸 CSRF 토큰을 검증한다.
                .csrf(csrf -> csrf
                        .requireCsrfProtectionMatcher(exchangeRequest)
                        .csrfTokenRepository(exchangeCsrfTokenRepository)
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
                // AbstractHttpConfigurer::disable - 해당 기능을 끄는 메서드 참조 표현
                .formLogin(AbstractHttpConfigurer::disable) // 기본 로그인, ID, PW 폼 로그인 처리 off
                .httpBasic(AbstractHttpConfigurer::disable) // Authorization: Basic ... 인증 off. Bearer JWT 인증과 별개
                .logout(AbstractHttpConfigurer::disable) // security 기본 로그아웃 처리 off
                .requestCache(AbstractHttpConfigurer::disable) // 인증 전에 접근했던 요청을 저장했다가 로그인 후 다시 이동시키는 기능 off
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)) // session stateless 설정
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler)) // JWT 인증, 권한 오류 처리
                .authorizeHttpRequests(authorize -> authorize
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll() // 서버가 오류를 처리하기 위해 내부적으로 실행하는 Error 디스패치 허용
                        .requestMatchers(authenticatedSseDispatch).permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll() // 모든 경로 OPTIONS 요청 허용. CORS 사전 요청 처리를 위한 설정
                        .requestMatchers(
                                // Swagger 경로
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/v3/api-docs",
                                "/v3/api-docs/**",
                                "/v3/api-docs.yaml").permitAll()
                        // GitHub OAuth 인증 시작과 콜백은 브라우저의 GET 이동으로 처리한다.
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/auth/github",
                                "/api/v1/auth/github/callback").permitAll()
                        .requestMatchers(exchangeRequest).permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CookieCsrfTokenRepository exchangeCsrfTokenRepository(
            @Value("${server.servlet.session.cookie.secure:false}") boolean secureSessionCookie
    ) {
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repository.setCookiePath("/");
        repository.setCookieCustomizer(cookie -> {
            cookie.sameSite("Lax");
            if (secureSessionCookie) {
                cookie.secure(true);
            }
        });
        return repository;
    }
}

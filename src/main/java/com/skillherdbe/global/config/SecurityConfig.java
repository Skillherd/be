package com.skillherdbe.global.config;

import com.skillherdbe.global.security.JwtAccessDeniedHandler;
import com.skillherdbe.global.security.JwtAuthenticationEntryPoint;
import com.skillherdbe.global.security.JwtAuthenticationFilter;
import com.skillherdbe.global.security.JwtProvider;
import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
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
            UrlBasedCorsConfigurationSource corsConfigurationSource
    ) throws Exception {
        JwtAuthenticationFilter jwtAuthenticationFilter =
                new JwtAuthenticationFilter(jwtProvider, authenticationEntryPoint);

        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                // AbstractHttpConfigurer::disable - 해당 기능을 끄는 메서드 참조 표현
                .csrf(AbstractHttpConfigurer::disable) // security csrf 토큰 검사 off. JWT를 쿠키에 담아 브라우저가 자동 전송하도록 변경 시 CSRF 방어 재검토가 필요함.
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
                        .anyRequest().authenticated())
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}

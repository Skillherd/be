package com.skillherdbe.global.security;

import com.skillherdbe.global.exception.CustomException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String ACCESS_TOKEN_EXPIRES_AT_ATTRIBUTE = "skillherd.accessTokenExpiresAt";

    private final JwtProvider jwtProvider;
    private final JwtAuthenticationEntryPoint authenticationEntryPoint;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (!StringUtils.startsWithIgnoreCase(authorization, "Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            JwtProvider.AccessTokenAuthentication accessToken =
                    jwtProvider.authenticateAccessToken(authorization.substring(7).trim());
            AbstractAuthenticationToken authentication = accessToken.authentication();
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            request.setAttribute(ACCESS_TOKEN_EXPIRES_AT_ATTRIBUTE, accessToken.expiresAt());
        } catch (CustomException exception) {
            SecurityContextHolder.clearContext();
            request.setAttribute(JwtAuthenticationEntryPoint.ERROR_CODE_ATTRIBUTE, exception.getErrorCode());
            authenticationEntryPoint.commence(request, response,
                    new InsufficientAuthenticationException(exception.getMessage(), exception));
            return;
        }

        filterChain.doFilter(request, response);
    }
}

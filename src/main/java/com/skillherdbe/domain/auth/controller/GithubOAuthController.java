package com.skillherdbe.domain.auth.controller;

import com.skillherdbe.domain.auth.service.GithubOAuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class GithubOAuthController implements GithubOAuthControllerDocs {

    private final GithubOAuthService githubOAuthService;
    private final CookieCsrfTokenRepository exchangeCsrfTokenRepository;

    @Override
    public ResponseEntity<Void> start(HttpServletRequest request, HttpServletResponse response) {
        setOAuthResponseHeaders(response);
        return ResponseEntity.status(HttpStatus.FOUND).location(githubOAuthService.start(request)).build();
    }

    @Override
    public ResponseEntity<Void> callback(
            MultiValueMap<String, String> query, HttpServletRequest request, HttpServletResponse response
    ) {
        setOAuthResponseHeaders(response);
        URI redirectUri = githubOAuthService.complete(request, query);
        // csrf 토큰을 생성하여 response에 "Set-Cookie: XSRF-TOKEN=..."을 추가
        CsrfToken csrfToken = exchangeCsrfTokenRepository.generateToken(request);
        exchangeCsrfTokenRepository.saveToken(csrfToken, request, response);
        return ResponseEntity.status(HttpStatus.FOUND).location(redirectUri).build();
    }

    private void setOAuthResponseHeaders(HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setHeader("Referrer-Policy", "no-referrer");
    }
}

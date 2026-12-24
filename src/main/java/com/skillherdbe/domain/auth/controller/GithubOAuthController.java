package com.skillherdbe.domain.auth.controller;

import com.skillherdbe.domain.auth.service.GithubOAuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class GithubOAuthController implements GithubOAuthControllerDocs {

    private final GithubOAuthService githubOAuthService;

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
        return ResponseEntity.status(HttpStatus.FOUND).location(githubOAuthService.complete(request, query)).build();
    }

    private void setOAuthResponseHeaders(HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setHeader("Referrer-Policy", "no-referrer");
    }
}

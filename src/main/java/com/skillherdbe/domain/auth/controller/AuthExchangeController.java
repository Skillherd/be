package com.skillherdbe.domain.auth.controller;

import com.skillherdbe.domain.auth.dto.AuthExchangeReqDto;
import com.skillherdbe.domain.auth.dto.AuthExchangeResDto;
import com.skillherdbe.domain.auth.service.AuthExchangeService;
import com.skillherdbe.global.response.GlobalResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.authentication.logout.CookieClearingLogoutHandler;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AuthExchangeController implements AuthExchangeControllerDocs {

    private static final CookieClearingLogoutHandler SESSION_COOKIE_CLEARER =
            new CookieClearingLogoutHandler("JSESSIONID");

    private final AuthExchangeService authExchangeService;
    private final CookieCsrfTokenRepository exchangeCsrfTokenRepository;

    @Override
    public ResponseEntity<GlobalResponse<AuthExchangeResDto>> exchange(
            AuthExchangeReqDto requestDto,
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        AuthExchangeResDto result = authExchangeService.exchange(request.getSession(false), requestDto.loginCode());
        // 기존 JSESSIONID 쿠키 만료(logout) 후 XSRF-TOKEN 쿠키 만료 
        SESSION_COOKIE_CLEARER.logout(request, response, null);
        exchangeCsrfTokenRepository.saveToken(null, request, response);

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(GlobalResponse.success(result));
    }
}

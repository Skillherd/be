package com.skillherdbe.domain.auth.controller;

import com.skillherdbe.domain.auth.dto.AuthExchangeReqDto;
import com.skillherdbe.domain.auth.dto.AuthExchangeResDto;
import com.skillherdbe.global.response.GlobalResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

@Tag(name = "Auth", description = "GitHub 로그인")
@RequestMapping("/api/v1/auth")
public interface AuthExchangeControllerDocs {

    @Operation(summary = "로그인 코드 교환", description = """
            ### 1. API 역할
            로그인 코드를 한 번 사용해 Skillherd 액세스 토큰을 발급합니다.
            ### 2. Request Header
            Content-Type은 application/json입니다. 브라우저는 콜백에서 받은 JSESSIONID와 XSRF-TOKEN 쿠키를 보냅니다.
            프론트는 XSRF-TOKEN 쿠키 값을 X-XSRF-TOKEN 헤더에 넣습니다.
            ### 3. Path Variable
            없음
            ### 4. Query String
            없음
            ### 5. Request Body
            loginCode는 콜백 리다이렉트 주소의 43자 로그인 교환 코드이며, 발급 후 60초 동안 유효합니다.
            ### 6. Response Header
            Cache-Control은 no-store입니다. 성공 시 Set-Cookie로 JSESSIONID와 XSRF-TOKEN을 만료시킵니다.
            ### 7. Response Body
            성공 시 status는 SUCCESS, code는 200 문자열이며, data.accessToken에 Skillherd 액세스 토큰을 반환합니다.
            """)
    @ApiResponse(responseCode = "200", description = "액세스 토큰 발급 및 로그인 세션 종료", useReturnTypeSchema = true,
            headers = @Header(name = "Set-Cookie", description = "JSESSIONID와 XSRF-TOKEN을 만료",
                    schema = @Schema(type = "string")))
    @ApiResponse(responseCode = "400", description = "요청 본문, 로그인 세션 또는 교환 코드가 유효하지 않음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "401", description = "함께 보낸 Bearer 토큰이 유효하지 않거나 만료됨",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "403", description = "CSRF 토큰이 누락되었거나 일치하지 않음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "404", description = "교환 코드에 연결된 회원을 찾을 수 없음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "415", description = "지원하지 않는 요청 본문 형식",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "500", description = "회원 조회 또는 토큰 발급 처리 실패",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @SecurityRequirements
    @PostMapping(path = "/exchange", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<GlobalResponse<AuthExchangeResDto>> exchange(
            @Valid @RequestBody AuthExchangeReqDto requestDto,
            HttpServletRequest request,
            HttpServletResponse response
    );
}

package com.skillherdbe.domain.auth.controller;

import com.skillherdbe.global.response.GlobalResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Tag(name = "Auth", description = "GitHub 로그인")
@RequestMapping("/api/v1/auth/github")
public interface GithubOAuthControllerDocs {

    @Operation(summary = "GitHub 로그인 시작", description = """
            ### 1. API 역할
            로그인 시도를 저장하고 브라우저를 GitHub 승인 화면으로 이동시킵니다.
            ### 2. Request Header
            인증과 Content-Type은 필요하지 않습니다.
            ### 3. Path Variable
            없음
            ### 4. Query String
            없음
            ### 5. Request Body
            없음
            ### 6. Response Header
            Location에 GitHub 인가 URL이 들어 있습니다. 브라우저는 세션 쿠키로 콜백을 이어갑니다.
            ### 7. Response Body
            성공 응답의 본문은 없습니다. 오류 응답은 status, code, message를 반환합니다.
            """)
    @ApiResponse(responseCode = "302", description = "GitHub 인가 화면으로 이동",
            headers = @Header(name = "Location", schema = @Schema(type = "string", format = "uri")),
            content = @Content)
    @ApiResponse(responseCode = "401", description = "함께 보낸 Bearer 토큰이 유효하지 않거나 만료됨",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "500", description = "로그인 시도 생성 또는 저장 실패",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @SecurityRequirements
    @GetMapping
    ResponseEntity<Void> start(HttpServletRequest request, HttpServletResponse response);

    @Operation(summary = "GitHub 인증 결과 처리", description = """
            ### 1. API 역할
            GitHub 승인 결과를 확인하고 회원을 연결한 뒤 로그인 교환 코드를 발급합니다.
            ### 2. Request Header
            로그인 시작 때 발급된 세션 쿠키를 사용합니다.
            ### 3. Path Variable
            없음
            ### 4. Query String
            state는 필수입니다. 승인 시 code, 실패 시 error가 전달됩니다.
            error_description과 error_uri는 GitHub가 필요한 경우 전달합니다.
            ### 5. Request Body
            없음
            ### 6. Response Header
            Location에 loginCode 쿼리가 포함된 프론트엔드 완료 주소를 반환합니다.
            교환 코드와 회원 ID는 콜백 검증에 사용한 세션에 저장하며, 코드 유효기간은 60초입니다.
            Set-Cookie로 JSESSIONID를 갱신하고 교환 요청에 사용할 XSRF-TOKEN을 발급합니다.
            ### 7. Response Body
            성공 응답의 본문은 없습니다. 오류 응답은 status, code, message를 반환합니다.
            """, parameters = {
            @Parameter(name = "state", in = ParameterIn.QUERY, required = true, description = "로그인 시도 검증값"),
            @Parameter(name = "code", in = ParameterIn.QUERY, description = "승인 시 발급되는 일회용 인가 코드"),
            @Parameter(name = "error", in = ParameterIn.QUERY, description = "실패 시 전달되는 GitHub 오류 코드"),
            @Parameter(name = "error_description", in = ParameterIn.QUERY, description = "GitHub 오류 설명"),
            @Parameter(name = "error_uri", in = ParameterIn.QUERY, description = "GitHub 오류 안내 주소")
    })
    @ApiResponse(responseCode = "302", description = "loginCode가 포함된 프론트엔드 완료 주소로 이동",
            headers = @Header(name = "Location", schema = @Schema(type = "string", format = "uri")),
            content = @Content)
    @ApiResponse(responseCode = "400", description = "쿼리, 로그인 시도 또는 GitHub 인가 코드가 유효하지 않음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "401", description = "함께 보낸 Bearer 토큰이 유효하지 않거나 만료됨",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "403", description = "GitHub 권한 요청 승인 거부",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "409", description = "회원 정보 저장 중 데이터 충돌",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "500", description = "GitHub 요청, 회원 처리 또는 로그인 코드 발급 실패",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @SecurityRequirements
    @GetMapping("/callback")
    ResponseEntity<Void> callback(
            @Parameter(hidden = true) @RequestParam MultiValueMap<String, String> query,
            HttpServletRequest request,
            HttpServletResponse response
    );
}

package com.skillherdbe.domain.member.controller;

import com.skillherdbe.domain.member.dto.MemberProfileResDto;
import com.skillherdbe.global.response.GlobalResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Tag(name = "Member", description = "회원 정보")
@RequestMapping("/api/v1/members")
public interface MemberControllerDocs {

    @Operation(summary = "로그인한 회원 정보 조회", description = """
            ### 1. API 역할
            검증된 JWT의 sub로 로그인한 회원을 식별하고 저장된 GitHub 프로필을 조회합니다.
            ### 2. Request Header
            Authorization 헤더에 Skillherd Bearer 토큰이 필요합니다.
            ### 3. Path Variable
            없음
            ### 4. Query String
            없음
            ### 5. Request Body
            없음
            ### 6. Response Header
            Content-Type은 application/json입니다.
            인증 실패 응답에는 WWW-Authenticate 헤더에 Bearer가 포함됩니다.
            ### 7. Response Body
            status는 SUCCESS, code는 200 문자열, message는 "요청을 처리했습니다."입니다.
            data에는 Skillherd 내부 회원 ID인 memberId와 GitHub 계정의 githubId, githubLogin이 포함됩니다.
            프로필의 name, avatarUrl, email 값이 없으면 해당 필드에 null을 반환합니다.
            """)
    @ApiResponse(responseCode = "200", description = "로그인한 회원 정보 조회 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401",
            description = "인증 헤더 누락 또는 Bearer 방식 미사용(UNAUTHORIZED), 토큰 검증 실패(INVALID_TOKEN), 토큰 만료(EXPIRED_TOKEN)",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(example = "Bearer")),
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "404", description = "토큰에 해당하는 회원을 찾을 수 없음(NOT_FOUND)",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "500", description = "회원 정보 조회 중 내부 오류(INTERNAL_SERVER_ERROR)",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/me")
    ResponseEntity<GlobalResponse<MemberProfileResDto>> getCurrentMember(
            @Parameter(hidden = true) @AuthenticationPrincipal Long memberId
    );
}

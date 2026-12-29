package com.skillherdbe.domain.github.controller;

import com.skillherdbe.domain.github.dto.GithubRepositoryResDto;
import com.skillherdbe.global.response.GlobalResponse;
import com.skillherdbe.global.response.GlobalSliceResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Tag(name = "GitHub", description = "GitHub 저장소 연동")
@RequestMapping("/api/v1/github/repositories")
public interface GithubRepositoryControllerDocs {

    @Operation(summary = "연결 가능한 GitHub 저장소 조회", description = """
            ### 1. API 역할
            GitHub App 설치 범위에서 로그인한 회원에게 접근 권한이 있는 저장소를 조회합니다.
            ### 2. Request Header
            Authorization 헤더에 Skillherd Bearer 토큰이 필요합니다.
            ### 3. Path Variable
            없음
            ### 4. Query String
            page는 1부터 시작하며 기본값은 1입니다. size는 1~100이며 기본값은 20입니다.
            ### 5. Request Body
            없음
            ### 6. Response Header
            Content-Type은 application/json이며 성공 응답의 Cache-Control은 no-store입니다.
            인증 실패 응답에는 WWW-Authenticate: Bearer가 포함됩니다.
            ### 7. Response Body
            status는 SUCCESS, code는 200 문자열, message는 "요청을 처리했습니다."입니다.
            data.content에는 repositoryId, fullName, htmlUrl, private가 포함됩니다.
            저장소 ID가 같은 항목은 한 번 반환하고 fullName, repositoryId 순으로 정렬합니다.
            data.page와 data.size는 적용한 페이지와 크기이며 data.hasNext는 다음 페이지 유무입니다.
            조회할 수 있는 저장소가 없으면 data.content는 빈 배열입니다.
            """)
    @ApiResponse(responseCode = "200", description = "연결 가능한 GitHub 저장소 목록 조회 성공",
            useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "페이지 요청 값이 유효하지 않음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "401", description = "Skillherd 토큰 누락, 만료 또는 검증 실패",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(example = "Bearer")),
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "404", description = "토큰에 연결된 회원을 찾을 수 없음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "500", description = "GitHub App 설정 또는 내부 처리 오류",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "502", description = "GitHub API 호출 실패 또는 비정상 응답",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping
    ResponseEntity<GlobalResponse<GlobalSliceResponse<GithubRepositoryResDto>>> listRepositories(
            @Parameter(hidden = true) @AuthenticationPrincipal Long memberId,
            @Parameter(description = "페이지 번호 (기본값 1)", required = false)
            @RequestParam(name = "page", defaultValue = "1") @Min(1) int page,
            @Parameter(description = "페이지 크기 (1~100, 기본값 20)", required = false)
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size
    );
}

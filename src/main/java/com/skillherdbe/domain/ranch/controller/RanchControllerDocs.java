package com.skillherdbe.domain.ranch.controller;

import com.skillherdbe.domain.ranch.dto.RanchCreateReqDto;
import com.skillherdbe.domain.ranch.dto.RanchCreateResDto;
import com.skillherdbe.global.response.GlobalResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

@Tag(name = "Ranch", description = "Ranch 관리")
@RequestMapping("/api/v1/ranches")
public interface RanchControllerDocs {

    @Operation(summary = "Ranch 생성", description = """
            ### 1. API 역할
            회원이 연결할 수 있는 GitHub 저장소로 Ranch를 생성합니다.
            Ranch 생성과 요청자의 OWNER 멤버십 등록을 같은 트랜잭션에서 처리합니다.
            ### 2. Request Header
            Authorization 헤더에 Skillherd Bearer 토큰이 필요하며 Content-Type은 application/json입니다.
            ### 3. Path Variable
            없음
            ### 4. Query String
            없음
            ### 5. Request Body
            name은 앞뒤 공백을 제외해 1~100자입니다. description은 생략하거나 null로 보낼 수 있습니다.
            repositoryId는 연결할 GitHub 저장소의 양의 64비트 정수 ID입니다.
            ### 6. Response Header
            생성 성공 시 Location에 Ranch 목록 조회 경로 /api/v1/ranches를 반환합니다.
            인증 실패 응답에는 WWW-Authenticate: Bearer가 포함됩니다.
            ### 7. Response Body
            status는 SUCCESS, code는 201 문자열, message는 "요청을 처리했습니다."입니다.
            data에는 ranchId, name, description, githubRepository, myRole, updatedAt이 포함됩니다.
            githubRepository에는 fullName과 htmlUrl이 포함되며 myRole은 OWNER입니다.
            """)
    @ApiResponse(responseCode = "201", description = "Ranch 생성 및 OWNER 멤버십 등록 성공",
            useReturnTypeSchema = true, headers = @Header(name = "Location",
                    description = "Ranch 목록 조회 경로", schema = @Schema(example = "/api/v1/ranches")))
    @ApiResponse(responseCode = "400", description = "Ranch 이름 또는 저장소 ID가 유효하지 않음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "401", description = "Skillherd 토큰 누락, 만료 또는 검증 실패",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(example = "Bearer")),
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "404", description = "회원이 없거나 연결 가능한 저장소 목록에 요청한 저장소가 없음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "409", description = "Ranch 또는 멤버십 저장 중 데이터 무결성 제약 위반",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "415", description = "지원하지 않는 요청 본문 형식",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "500", description = "GitHub App 설정 또는 내부 처리 오류",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "502", description = "GitHub API 호출 실패 또는 비정상 응답",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<GlobalResponse<RanchCreateResDto>> createRanch(
            @Parameter(hidden = true) @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody RanchCreateReqDto request
    );
}

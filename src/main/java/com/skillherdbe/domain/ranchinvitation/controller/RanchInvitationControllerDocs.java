package com.skillherdbe.domain.ranchinvitation.controller;

import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationBatchCreateResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationCreateReqDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationCreateResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInviteCandidatesResDto;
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
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Tag(name = "Ranch Invitation", description = "Ranch 팀원 초대")
@RequestMapping("/api/v1/ranches")
public interface RanchInvitationControllerDocs {

    @Operation(summary = "Ranch 초대 생성", description = """
            ### 1. API 역할
            Ranch OWNER가 지정한 회원에게 24시간 동안 수락할 수 있는 초대를 보냅니다.
            기존 팀원이거나 만료 전 미처리 초대가 있으면 409를 반환합니다.
            대상 회원이 이전 초대를 거절한 뒤에는 새 초대를 보낼 수 있습니다.
            ### 2. Request Header
            Authorization 헤더에 Skillherd Bearer 토큰이 필요합니다. Content-Type은 application/json입니다.
            ### 3. Path Variable
            ranchId는 초대를 생성할 Ranch의 양의 정수 ID입니다.
            ### 4. Query String
            없음
            ### 5. Request Body
            role은 초대 수락 시 부여할 OWNER 또는 MEMBER입니다.
            targetMemberId는 초대받을 Skillherd 회원의 양의 정수 ID입니다.
            두 필드 모두 필수입니다.
            ### 6. Response Header
            Content-Type은 application/json입니다. 인증 실패 시 WWW-Authenticate 헤더에 Bearer를 반환합니다.
            ### 7. Response Body
            status는 SUCCESS, code는 201 문자열, message는 "요청을 처리했습니다."입니다.
            data에는 invitationId, ranchId, invitedByMemberId, targetMemberId, role이 포함됩니다.
            createdAt과 expiresAt은 ISO 8601 시각이며 만료 시각은 생성 후 24시간입니다.
            isWatched, isAccepted, isRefused는 생성 시 false입니다.
            watchedAt, acceptedAt, refusedAt은 생성 시 null입니다.
            """)
    @ApiResponse(responseCode = "201", description = "Ranch 초대 생성 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "경로 변수 또는 요청 본문이 유효하지 않음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "401", description = "Skillherd 토큰 누락, 검증 실패 또는 만료",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(example = "Bearer")),
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "403", description = "요청자의 Ranch 역할이 MEMBER임",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "404", description = "접근할 수 있는 Ranch 또는 초대 대상 회원이 없음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "409", description = "이미 참여 중인 대상이거나 만료 전 미처리 초대가 있음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "415", description = "지원하지 않는 요청 본문 형식",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "500", description = "초대 생성 중 내부 오류",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping(value = "/{ranchId}/invitations", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<GlobalResponse<RanchInvitationCreateResDto>> createInvitation(
            @Parameter(hidden = true) @AuthenticationPrincipal Long requesterId,
            @Parameter(description = "대상 Ranch ID", required = true)
            @PathVariable("ranchId") @Positive Long ranchId,
            @Valid @RequestBody RanchInvitationCreateReqDto request
    );

    @Operation(summary = "Ranch 팀원 초대 후보 검색", description = """
            ### 1. API 역할
            Ranch OWNER가 아직 해당 Ranch에 참여하지 않은 Skillherd 회원을 GitHub 사용자명으로 검색합니다.
            ### 2. Request Header
            Authorization 헤더에 Skillherd Bearer 토큰이 필요합니다.
            ### 3. Path Variable
            ranchId는 대상 Ranch의 양의 정수 ID입니다.
            ### 4. Query String
            githubLogin은 필수 검색어입니다. 앞뒤 공백을 제거하고 대소문자를 구분하지 않고 부분 일치로 검색합니다.
            ### 5. Request Body
            없음
            ### 6. Response Header
            Content-Type은 application/json입니다. 인증 실패 시 WWW-Authenticate 헤더에 Bearer를 반환합니다.
            ### 7. Response Body
            status는 SUCCESS, code는 200 문자열, message는 "요청을 처리했습니다."입니다.
            data.candidates는 memberId, githubLogin, name, avatarUrl, publicEmail이 포함된 배열입니다.
            name, avatarUrl, publicEmail은 설정되지 않았으면 null입니다.
            대소문자를 무시한 GitHub 사용자명과 회원 ID를 차례로 기준 삼아 오름차순으로 정렬합니다.
            일치하는 후보가 없으면 빈 배열을 반환합니다.
            """)
    @ApiResponse(responseCode = "200", description = "Ranch 팀원 초대 후보 검색 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Ranch ID 또는 GitHub 사용자명 검색어가 유효하지 않음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "401", description = "Skillherd 토큰 누락, 검증 실패 또는 만료",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(example = "Bearer")),
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "403", description = "요청자의 Ranch 역할이 MEMBER임",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "404", description = "접근할 수 있는 Ranch가 없음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "500", description = "초대 후보 검색 중 내부 오류",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/{ranchId}/invite-candidates")
    ResponseEntity<GlobalResponse<RanchInviteCandidatesResDto>> searchInviteCandidates(
            @Parameter(hidden = true) @AuthenticationPrincipal Long requesterId,
            @Parameter(description = "대상 Ranch ID", required = true)
            @PathVariable("ranchId") @Positive Long ranchId,
            @Parameter(description = "검색할 GitHub 사용자명", required = true, example = "member")
            @RequestParam("githubLogin") @NotBlank String githubLogin
    );

    @Operation(summary = "GitHub Contributor 일괄 초대", description = """
            ### 1. API 역할
            Ranch OWNER가 연결된 GitHub 저장소의 Contributor 중 초대 가능한 Skillherd 회원에게 MEMBER 초대를 생성합니다.
            GitHub 계정 ID로 회원을 찾고, 기존 팀원과 수락 가능한 초대가 있는 회원을 제외합니다.
            ### 2. Request Header
            Authorization 헤더에 Skillherd Bearer 토큰이 필요합니다.
            ### 3. Path Variable
            ranchId는 초대를 생성할 Ranch의 양의 정수 ID입니다.
            ### 4. Query String
            없음
            ### 5. Request Body
            없음
            ### 6. Response Header
            Content-Type은 application/json입니다. 인증 실패 시 WWW-Authenticate 헤더에 Bearer를 반환합니다.
            ### 7. Response Body
            status는 SUCCESS, code는 200 문자열, message는 "요청을 처리했습니다."입니다.
            data.created의 각 항목에는 단건 초대 생성 응답과 같은 invitationId, ranchId, invitedByMemberId,
            targetMemberId, role, createdAt, expiresAt, isWatched, watchedAt, isAccepted, acceptedAt,
            isRefused, refusedAt이 포함됩니다. 시각은 ISO 8601 UTC 형식이며 아직 발생하지 않은 상태 시각은 null입니다.
            data.counts는 created, alreadyMembers, alreadyInvited, unregistered를 반환합니다.
            """)
    @ApiResponse(responseCode = "200", description = "GitHub Contributor 일괄 초대 처리 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "대상 Ranch ID가 유효하지 않음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "401", description = "Skillherd 토큰 누락, 검증 실패 또는 만료",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(example = "Bearer")),
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "403", description = "Ranch OWNER 권한이 필요함",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "404", description = "접근할 수 있는 Ranch가 없음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "409", description = "접근 가능한 GitHub 저장소 연결과 충돌",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "500", description = "Contributor 일괄 초대 중 내부 오류",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "502", description = "GitHub API 호출 또는 응답 처리 실패",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping("/{ranchId}/invitations/import-contributors")
    ResponseEntity<GlobalResponse<RanchInvitationBatchCreateResDto>> importContributors(
            @Parameter(hidden = true) @AuthenticationPrincipal Long requesterId,
            @Parameter(description = "대상 Ranch ID", required = true)
            @PathVariable("ranchId") @Positive Long ranchId
    );
}

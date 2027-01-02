package com.skillherdbe.domain.ranchinvitation.controller;

import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationAcceptResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationDecisionReqDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationRefuseResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationUnreadCountResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationWatchResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchReceivedInvitationResDto;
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
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Tag(name = "Ranch Invitation", description = "Ranch 팀원 초대")
@RequestMapping("/api/v1/ranch-invitations")
public interface RanchReceivedInvitationControllerDocs {

    @Operation(summary = "내가 받은 Ranch 초대 목록 조회", description = """
            ### 1. API 역할
            로그인한 회원에게 온 미수락 초대를 조회합니다. 만료된 초대와 이미 참여 중인 Ranch의 초대는 제외합니다.
            읽음과 거절 상태가 모두 true인 초대는 목록에서 제외합니다.
            생성 시각과 초대 ID를 차례로 기준 삼아 내림차순으로 정렬합니다.
            ### 2. Request Header
            Authorization 헤더에 Skillherd Bearer 토큰이 필요합니다.
            ### 3. Path Variable
            없음
            ### 4. Query String
            page는 1부터 시작하며 기본값은 1입니다. size는 1~100이며 기본값은 20입니다.
            (page - 1) * size는 2,147,483,647 이하여야 합니다.
            ### 5. Request Body
            없음
            ### 6. Response Header
            Content-Type은 application/json입니다. 인증 실패 시 WWW-Authenticate 헤더에 Bearer를 반환합니다.
            ### 7. Response Body
            status는 SUCCESS, code는 200 문자열, message는 "요청을 처리했습니다."입니다.
            data.content의 각 초대에는 invitationId, ranch, invitedBy, role, createdAt, expiresAt,
            isWatched, watchedAt, isRefused, refusedAt이 포함됩니다.
            ranch는 ranchId, name, description을, invitedBy는 memberId, githubLogin, name을 반환합니다.
            시간은 ISO 8601 UTC 형식입니다. Ranch 설명, 발신자 이름, 읽음·거절 시각은 미설정 시 null입니다.
            data.page와 data.size는 적용한 페이지와 크기이며 data.hasNext는 다음 페이지 유무입니다.
            해당 초대가 없으면 data.content는 빈 배열입니다.
            """)
    @ApiResponse(responseCode = "200", description = "받은 Ranch 초대 목록 조회 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "페이지 값 또는 조회 오프셋이 유효하지 않음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "401", description = "Skillherd 토큰 누락, 검증 실패 또는 만료",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(example = "Bearer")),
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "500", description = "받은 Ranch 초대 목록 조회 중 내부 오류",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/me")
    ResponseEntity<GlobalResponse<GlobalSliceResponse<RanchReceivedInvitationResDto>>> listReceivedInvitations(
            @Parameter(hidden = true) @AuthenticationPrincipal Long memberId,
            @Parameter(description = "페이지 번호 (기본값 1)", required = false)
            @RequestParam(name = "page", defaultValue = "1") @Min(1) int page,
            @Parameter(description = "페이지 크기 (1~100, 기본값 20)", required = false)
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size
    );

    @Operation(summary = "내가 안 읽은 Ranch 초대 개수 조회", description = """
            ### 1. API 역할
            받은 Ranch 초대 목록에 표시되는 초대 중 아직 읽지 않은 전체 개수를 조회합니다.
            만료되거나 수락된 초대와 이미 참여 중인 Ranch의 초대는 제외합니다.
            ### 2. Request Header
            Authorization 헤더에 Skillherd Bearer 토큰이 필요합니다.
            ### 3. Path Variable
            없음
            ### 4. Query String
            없음
            ### 5. Request Body
            없음
            ### 6. Response Header
            Content-Type은 application/json입니다. 인증 실패 시 WWW-Authenticate 헤더에 Bearer를 반환합니다.
            ### 7. Response Body
            status는 SUCCESS, code는 200 문자열, message는 "요청을 처리했습니다."입니다.
            data.unreadCount는 읽지 않은 초대의 전체 개수이며, 해당하는 초대가 없으면 0입니다.
            """)
    @ApiResponse(responseCode = "200", description = "안 읽은 Ranch 초대 개수 조회 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Skillherd 토큰 누락, 검증 실패 또는 만료",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(example = "Bearer")),
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "500", description = "안 읽은 Ranch 초대 개수 조회 중 내부 오류",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/me/unread-count")
    ResponseEntity<GlobalResponse<RanchInvitationUnreadCountResDto>> getUnreadInvitationCount(
            @Parameter(hidden = true) @AuthenticationPrincipal Long memberId
    );

    @Operation(summary = "Ranch 초대 읽음 처리", description = """
            ### 1. API 역할
            로그인한 초대 대상 회원이 개별 초대를 열면 최초 조회 시각을 기록합니다.
            같은 초대를 다시 열면 저장된 최초 조회 시각을 반환합니다.
            ### 2. Request Header
            Authorization 헤더에 Skillherd Bearer 토큰이 필요합니다.
            ### 3. Path Variable
            invitationId는 1 이상의 Ranch 초대 ID입니다.
            ### 4. Query String
            없음
            ### 5. Request Body
            없음
            ### 6. Response Header
            Content-Type은 application/json입니다. 인증 실패 시 WWW-Authenticate 헤더에 Bearer를 반환합니다.
            ### 7. Response Body
            status는 SUCCESS, code는 200 문자열, message는 "요청을 처리했습니다."입니다.
            data의 invitationId는 초대 ID이며 isWatched는 true입니다.
            watchedAt은 최초 조회 시각이며 ISO 8601 UTC 형식입니다.
            """)
    @ApiResponse(responseCode = "200", description = "Ranch 초대 읽음 처리 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "초대 ID가 유효하지 않음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "401", description = "Skillherd 토큰 누락, 검증 실패 또는 만료",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(example = "Bearer")),
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "403", description = "초대 대상 회원만 읽음 처리할 수 있음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "404", description = "초대를 찾을 수 없음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "500", description = "Ranch 초대 읽음 처리 중 내부 오류",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @SecurityRequirement(name = "bearerAuth")
    @PatchMapping("/{invitationId}/watch")
    ResponseEntity<GlobalResponse<RanchInvitationWatchResDto>> watchInvitation(
            @Parameter(hidden = true) @AuthenticationPrincipal Long memberId,
            @Parameter(description = "읽음 처리할 초대 ID", required = true)
            @PathVariable("invitationId") @Positive Long invitationId
    );

    @Operation(summary = "Ranch 초대 수락", description = """
            ### 1. API 역할
            초대 대상 회원이 유효한 초대를 수락하면 초대에 지정된 역할로 Ranch에 참여합니다.
            이미 수락했고 현재 참여 중이면 최초 수락 시각과 현재 역할을 반환합니다.
            ### 2. Request Header
            Authorization 헤더에 Skillherd Bearer 토큰이 필요합니다. Content-Type은 application/json입니다.
            ### 3. Path Variable
            없음
            ### 4. Query String
            없음
            ### 5. Request Body
            invitationId는 수락할 초대의 ID이며 필수입니다. 1 이상의 정수를 받습니다.
            ### 6. Response Header
            Content-Type은 application/json입니다. 인증 실패 시 WWW-Authenticate 헤더에 Bearer를 반환합니다.
            ### 7. Response Body
            status는 SUCCESS, code는 200 문자열, message는 "요청을 처리했습니다."입니다.
            data에 invitationId, ranchId, memberId, 현재 Ranch role, isAccepted, acceptedAt을 반환합니다.
            isAccepted는 true이며 acceptedAt은 최초 수락 시각을 ISO 8601 UTC 형식으로 반환합니다.
            """)
    @ApiResponse(responseCode = "200", description = "Ranch 초대 수락 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "초대 ID가 유효하지 않음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "401", description = "Skillherd 토큰 누락, 검증 실패 또는 만료",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(example = "Bearer")),
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "403", description = "초대 대상 회원만 수락할 수 있음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "404", description = "초대 또는 Ranch를 찾을 수 없음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "409", description = "거절된 초대, 만료된 초대 또는 Ranch 참여 상태와 충돌",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "415", description = "지원하지 않는 요청 Content-Type",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "500", description = "Ranch 초대 수락 중 내부 오류",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @SecurityRequirement(name = "bearerAuth")
    @PostMapping(value = "/accept", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<GlobalResponse<RanchInvitationAcceptResDto>> acceptInvitation(
            @Parameter(hidden = true) @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody RanchInvitationDecisionReqDto request
    );

    @Operation(summary = "Ranch 초대 거절", description = """
            ### 1. API 역할
            초대 대상 회원이 유효한 미수락 초대를 거절하면 최초 거절 시각을 기록합니다.
            거절한 초대에 재요청하면 저장된 최초 거절 시각을 반환합니다.
            ### 2. Request Header
            Authorization 헤더에 Skillherd Bearer 토큰이 필요합니다. Content-Type은 application/json입니다.
            ### 3. Path Variable
            없음
            ### 4. Query String
            없음
            ### 5. Request Body
            invitationId는 거절할 초대의 ID이며 필수입니다. 1 이상의 정수를 받습니다.
            ### 6. Response Header
            Content-Type은 application/json입니다. 인증 실패 시 WWW-Authenticate 헤더에 Bearer를 반환합니다.
            ### 7. Response Body
            status는 SUCCESS, code는 200 문자열, message는 "요청을 처리했습니다."입니다.
            data의 invitationId는 초대 ID이며 isRefused는 true입니다.
            refusedAt은 최초 거절 시각이며 ISO 8601 UTC 형식입니다.
            """)
    @ApiResponse(responseCode = "200", description = "Ranch 초대 거절 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "초대 ID가 유효하지 않음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "401", description = "Skillherd 토큰 누락, 검증 실패 또는 만료",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(example = "Bearer")),
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "403", description = "초대 대상 회원만 거절할 수 있음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "404", description = "초대 또는 Ranch를 찾을 수 없음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "409", description = "수락한 초대 또는 만료된 초대의 최초 거절 요청",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "415", description = "지원하지 않는 요청 Content-Type",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "500", description = "Ranch 초대 거절 중 내부 오류",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @SecurityRequirement(name = "bearerAuth")
    @PatchMapping(value = "/refuse", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<GlobalResponse<RanchInvitationRefuseResDto>> refuseInvitation(
            @Parameter(hidden = true) @AuthenticationPrincipal Long memberId,
            @Valid @RequestBody RanchInvitationDecisionReqDto request
    );
}

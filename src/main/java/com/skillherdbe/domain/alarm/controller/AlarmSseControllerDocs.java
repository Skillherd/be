package com.skillherdbe.domain.alarm.controller;

import com.skillherdbe.global.response.GlobalResponse;
import com.skillherdbe.global.security.JwtAuthenticationFilter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Tag(name = "Alarm", description = "브라우저 알림")
@RequestMapping("/api/v1/ranch-invitations")
public interface AlarmSseControllerDocs {

    @Operation(summary = "SSE 연결 요청", description = """
            ### 1. API 역할
            로그인한 회원의 브라우저에 Ranch 초대 알림을 받을 SSE 연결을 엽니다.
            탭마다 연결을 등록하며, 각 연결은 요청에 사용한 Access Token의 만료 시각에 종료됩니다.

            ### 2. Request Header
            `Authorization` 헤더에 Skillherd Bearer 토큰을 넣습니다.
            브라우저는 `Accept` 헤더에 `text/event-stream`을 지정합니다.

            ### 3. Path Variable
            없음

            ### 4. Query String
            없음

            ### 5. Request Body
            없음

            ### 6. Response Header
            `Content-Type`은 `text/event-stream`, `Cache-Control`은 `no-store`입니다.

            ### 7. Response Body
            SSE 스트림을 반환합니다. 최초 프레임은 `connected` 주석이며 이후 `keep-alive` 주석을 보냅니다.
            `ranch-invitations.changed`는 새 초대를 받은 회원에게 `scope` 값 `received`를 전송합니다.
            브라우저는 `GET /api/v1/ranch-invitations/me/unread-count`를 호출하고, 열린 알림창의 목록도 갱신합니다.
            `ranch-invitations.decided`는 최초 수락·거절 시 초대를 보낸 회원에게 발행합니다.
            `invitationId`와 `ranchId`는 문자열이며 `decision`은 `ACCEPTED` 또는 `REFUSED`입니다.
            `targetGithubName`에는 응답한 회원의 이름 또는 GitHub 아이디, `message`에는 알림 문구를 담습니다.
            브라우저가 같은 Ranch 상세를 보고 있으면 팀원 목록을 갱신합니다.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "SSE 연결 성공",
                    content = @Content(mediaType = MediaType.TEXT_EVENT_STREAM_VALUE,
                            schema = @Schema(implementation = String.class))),
            @ApiResponse(responseCode = "401", description = "Skillherd 토큰 누락, 검증 실패 또는 만료",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = GlobalResponse.class))),
            @ApiResponse(responseCode = "406", description = "SSE 응답을 허용하지 않는 Accept 헤더",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = GlobalResponse.class))),
            @ApiResponse(responseCode = "500", description = "SSE 연결 초기화 오류",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = GlobalResponse.class)))
    })
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping(value = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    ResponseEntity<SseEmitter> subscribe(
            @Parameter(hidden = true) @AuthenticationPrincipal Long memberId,
            @Parameter(hidden = true) @RequestAttribute(JwtAuthenticationFilter.ACCESS_TOKEN_EXPIRES_AT_ATTRIBUTE)
            Instant expiresAt
    );
}

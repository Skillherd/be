package com.skillherdbe.domain.ranch.controller;

import com.skillherdbe.domain.ranch.dto.RanchCreateReqDto;
import com.skillherdbe.domain.ranch.dto.RanchCreateResDto;
import com.skillherdbe.domain.ranch.dto.RanchDetailResDto;
import com.skillherdbe.domain.ranch.dto.RanchListItemResDto;
import com.skillherdbe.domain.ranch.dto.RanchMemberRoleResDto;
import com.skillherdbe.domain.ranch.dto.RanchMemberRoleUpdateReqDto;
import com.skillherdbe.domain.ranch.dto.RanchMembersResDto;
import com.skillherdbe.domain.ranch.dto.RanchUpdateReqDto;
import com.skillherdbe.domain.ranch.dto.RanchUpdateResDto;
import com.skillherdbe.global.response.GlobalCursorSliceResponse;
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
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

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

    @Operation(summary = "Ranch 목록 조회", description = """
            ### 1. API 역할
            로그인한 회원이 참여 중인 Ranch와 각 Ranch에서 회원이 가진 역할을 조회합니다.
            updatedAt 내림차순으로 정렬하고, 수정 시각이 같으면 ranchId 내림차순으로 정렬합니다.
            ### 2. Request Header
            Authorization 헤더에 Skillherd Bearer 토큰이 필요합니다.
            ### 3. Path Variable
            없음
            ### 4. Query String
            cursor는 다음 조회 시작 위치를 담은 0 이상의 64비트 정수 문자열입니다.
            첫 요청에서는 생략하고, 다음 요청에는 이전 응답의 nextCursor를 전달합니다.
            size는 1~100이며 기본값은 20입니다.
            ### 5. Request Body
            없음
            ### 6. Response Header
            Content-Type은 application/json입니다.
            인증 실패 응답에는 WWW-Authenticate: Bearer가 포함됩니다.
            ### 7. Response Body
            status는 SUCCESS, code는 200 문자열, message는 "요청을 처리했습니다."입니다.
            data.content에는 ranchId, name, description, githubRepository, myRole, updatedAt이 포함됩니다.
            githubRepository에는 fullName과 htmlUrl이 포함되며 myRole은 OWNER 또는 MEMBER입니다.
            data.size는 요청에 적용한 목록 크기이고 data.totalCount는 회원이 참여 중인 전체 Ranch 건수입니다.
            data.hasNext는 다음 조회 구간의 유무이며, data.nextCursor는 다음 요청에 사용할 값입니다.
            조회 구간이 비어 있으면 content는 빈 배열이고, 다음 구간이 없으면 nextCursor는 null입니다.
            """)
    @ApiResponse(responseCode = "200", description = "Ranch 목록 조회 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "커서 또는 목록 크기가 유효하지 않음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "401", description = "Skillherd 토큰 누락, 만료 또는 검증 실패",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(example = "Bearer")),
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "500", description = "Ranch 목록 조회 중 내부 오류",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping
    ResponseEntity<GlobalResponse<GlobalCursorSliceResponse<RanchListItemResDto>>> listRanches(
            @Parameter(hidden = true) @AuthenticationPrincipal Long memberId,
            @Parameter(description = "다음 조회 커서 (첫 요청에서는 생략)", example = "20", required = false)
            @RequestParam(name = "cursor", required = false) String cursor,
            @Parameter(description = "목록 크기 (1~100, 기본값 20)", required = false)
            @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) int size
    );

    @Operation(summary = "Ranch 상세 조회", description = """
            ### 1. API 역할
            Ranch 팀원이 Ranch의 기본 정보, GitHub App 연결 상태와 팀원 목록을 조회합니다.
            ### 2. Request Header
            Authorization 헤더에 Skillherd Bearer 토큰이 필요합니다.
            ### 3. Path Variable
            ranchId는 조회할 Ranch의 양의 정수 ID입니다.
            ### 4. Query String
            없음
            ### 5. Request Body
            없음
            ### 6. Response Header
            인증 실패 응답에는 WWW-Authenticate: Bearer가 포함됩니다.
            ### 7. Response Body
            status는 SUCCESS, code는 200 문자열입니다. data에는 Ranch 정보와 memberCount, members가 포함됩니다.
            githubRepository.connected는 GitHub App의 저장소 접근 여부입니다.
            sharedSkillCount, sharedSkillList, processingInspection, latestInspectionResult는 현재 null입니다.
            """)
    @ApiResponse(responseCode = "200", description = "Ranch 상세 조회 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Ranch ID가 유효하지 않음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "401", description = "Skillherd 토큰 누락, 만료 또는 검증 실패",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(example = "Bearer")),
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "404", description = "조회할 수 있는 Ranch가 없음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "500", description = "내부 처리 오류",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "502", description = "GitHub API 호출 실패 또는 비정상 응답",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/{ranchId}")
    ResponseEntity<GlobalResponse<RanchDetailResDto>> getRanchDetail(
            @Parameter(hidden = true) @AuthenticationPrincipal Long memberId,
            @Parameter(description = "조회할 Ranch ID", required = true)
            @PathVariable("ranchId") @Positive Long ranchId
    );

    @Operation(summary = "Ranch 이름 수정", description = """
            ### 1. API 역할
            Ranch OWNER가 Ranch 이름을 수정합니다.
            ### 2. Request Header
            Authorization 헤더에 Skillherd Bearer 토큰이 필요하며 Content-Type은 application/json입니다.
            ### 3. Path Variable
            ranchId는 수정할 Ranch의 양의 정수 ID입니다.
            ### 4. Query String
            없음
            ### 5. Request Body
            name은 앞뒤 공백을 제외해 1~100자인 필수 문자열입니다.
            ### 6. Response Header
            인증 실패 응답에는 WWW-Authenticate: Bearer가 포함됩니다.
            ### 7. Response Body
            status는 SUCCESS, code는 200 문자열입니다.
            data에는 ranchId, name, description, githubRepository, myRole, updatedAt이 포함됩니다.
            """)
    @ApiResponse(responseCode = "200", description = "Ranch 이름 수정 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Ranch ID 또는 이름이 유효하지 않음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "401", description = "Skillherd 토큰 누락, 만료 또는 검증 실패",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(example = "Bearer")),
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "403", description = "요청자의 Ranch 역할이 MEMBER임",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "404", description = "수정 요청을 받을 수 있는 Ranch가 없음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "415", description = "지원하지 않는 요청 본문 형식",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "500", description = "내부 처리 오류",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @SecurityRequirement(name = "bearerAuth")
    @PatchMapping(value = "/{ranchId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<GlobalResponse<RanchUpdateResDto>> updateRanch(
            @Parameter(hidden = true) @AuthenticationPrincipal Long memberId,
            @Parameter(description = "수정할 Ranch ID", required = true)
            @PathVariable("ranchId") @Positive Long ranchId,
            @Valid @RequestBody RanchUpdateReqDto request
    );

    @Operation(summary = "Ranch 삭제", description = """
            ### 1. API 역할
            Ranch OWNER가 Ranch와 연결된 초대, 멤버십을 삭제합니다.
            ### 2. Request Header
            Authorization 헤더에 Skillherd Bearer 토큰이 필요합니다.
            ### 3. Path Variable
            ranchId는 삭제할 Ranch의 양의 정수 ID입니다.
            ### 4. Query String
            없음
            ### 5. Request Body
            없음
            ### 6. Response Header
            인증 실패 응답에는 WWW-Authenticate: Bearer가 포함됩니다.
            ### 7. Response Body
            삭제 성공 시 204 No Content를 반환합니다.
            """)
    @ApiResponse(responseCode = "204", description = "Ranch 삭제 성공", content = @Content)
    @ApiResponse(responseCode = "400", description = "Ranch ID가 유효하지 않음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "401", description = "Skillherd 토큰 누락, 만료 또는 검증 실패",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(example = "Bearer")),
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "403", description = "요청자의 Ranch 역할이 MEMBER임",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "404", description = "삭제 요청을 받을 수 있는 Ranch가 없음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "409", description = "삭제 중 연관 데이터의 무결성 충돌",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "500", description = "내부 처리 오류",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @SecurityRequirement(name = "bearerAuth")
    @DeleteMapping("/{ranchId}")
    ResponseEntity<Void> deleteRanch(
            @Parameter(hidden = true) @AuthenticationPrincipal Long memberId,
            @Parameter(description = "삭제할 Ranch ID", required = true)
            @PathVariable("ranchId") @Positive Long ranchId
    );

    @Operation(summary = "Ranch 팀원 목록 조회", description = """
            ### 1. API 역할
            Ranch에 참여 중인 회원이 팀원 목록과 역할을 조회합니다.
            팀원은 멤버십 ID 오름차순으로 반환합니다.
            ### 2. Request Header
            Authorization 헤더에 Skillherd Bearer 토큰이 필요합니다.
            ### 3. Path Variable
            ranchId는 조회할 Ranch의 양의 정수 ID입니다.
            ### 4. Query String
            없음
            ### 5. Request Body
            없음
            ### 6. Response Header
            인증 실패 응답에는 WWW-Authenticate: Bearer가 포함됩니다.
            ### 7. Response Body
            status는 SUCCESS, code는 200 문자열입니다.
            data.members는 memberId, githubLogin, name, avatarUrl, role을 담은 배열입니다.
            등록된 name 또는 avatarUrl이 없으면 해당 필드는 null입니다.
            """)
    @ApiResponse(responseCode = "200", description = "Ranch 팀원 목록 조회 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Ranch ID가 유효하지 않음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "401", description = "Skillherd 토큰 누락, 만료 또는 검증 실패",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(example = "Bearer")),
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "404", description = "조회할 수 있는 Ranch가 없음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "500", description = "내부 처리 오류",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @SecurityRequirement(name = "bearerAuth")
    @GetMapping("/{ranchId}/members")
    ResponseEntity<GlobalResponse<RanchMembersResDto>> listRanchMembers(
            @Parameter(hidden = true) @AuthenticationPrincipal Long requesterId,
            @Parameter(description = "조회할 Ranch ID", required = true)
            @PathVariable("ranchId") @Positive Long ranchId
    );

    @Operation(summary = "Ranch 팀원 제외", description = """
            ### 1. API 역할
            Ranch OWNER가 대상 회원의 Ranch 멤버십을 제외합니다.
            마지막 OWNER를 제외하는 요청은 409를 반환합니다.
            ### 2. Request Header
            Authorization 헤더에 Skillherd Bearer 토큰이 필요합니다.
            ### 3. Path Variable
            ranchId는 대상 Ranch ID이고 memberId는 제외할 Skillherd 회원 ID입니다.
            두 값 모두 양의 정수입니다.
            ### 4. Query String
            없음
            ### 5. Request Body
            없음
            ### 6. Response Header
            인증 실패 응답에는 WWW-Authenticate: Bearer가 포함됩니다.
            ### 7. Response Body
            팀원 제외 성공 시 204 No Content를 반환합니다.
            """)
    @ApiResponse(responseCode = "204", description = "Ranch 팀원 제외 성공", content = @Content)
    @ApiResponse(responseCode = "400", description = "Ranch ID 또는 회원 ID가 유효하지 않음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "401", description = "Skillherd 토큰 누락, 만료 또는 검증 실패",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(example = "Bearer")),
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "403", description = "요청자의 Ranch 역할이 MEMBER임",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "404", description = "접근할 수 있는 Ranch 또는 대상 팀원이 없음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "409", description = "마지막 OWNER를 제외할 수 없음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "500", description = "내부 처리 오류",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @SecurityRequirement(name = "bearerAuth")
    @DeleteMapping("/{ranchId}/members/{memberId}")
    ResponseEntity<Void> removeRanchMember(
            @Parameter(hidden = true) @AuthenticationPrincipal Long requesterId,
            @Parameter(description = "대상 Ranch ID", required = true)
            @PathVariable("ranchId") @Positive Long ranchId,
            @Parameter(description = "제외할 Skillherd 회원 ID", required = true)
            @PathVariable("memberId") @Positive Long targetMemberId
    );

    @Operation(summary = "Ranch 팀원 권한 변경", description = """
            ### 1. API 역할
            Ranch OWNER가 팀원의 역할을 변경합니다.
            같은 역할을 요청하면 현재 값을 반환하고, 마지막 OWNER를 MEMBER로 변경하려 하면 409를 반환합니다.
            ### 2. Request Header
            Authorization 헤더에 Skillherd Bearer 토큰이 필요하며 Content-Type은 application/json입니다.
            ### 3. Path Variable
            ranchId는 대상 Ranch ID이고 memberId는 권한을 변경할 Skillherd 회원 ID입니다.
            두 값 모두 양의 정수입니다.
            ### 4. Query String
            없음
            ### 5. Request Body
            role은 OWNER 또는 MEMBER 값을 갖는 필수 문자열입니다.
            ### 6. Response Header
            인증 실패 응답에는 WWW-Authenticate: Bearer가 포함됩니다.
            ### 7. Response Body
            status는 SUCCESS, code는 200 문자열입니다.
            data에는 ranchId, memberId와 팀원의 현재 role이 포함됩니다.
            """)
    @ApiResponse(responseCode = "200", description = "Ranch 팀원 권한 응답 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Ranch ID, 회원 ID 또는 역할이 유효하지 않음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "401", description = "Skillherd 토큰 누락, 만료 또는 검증 실패",
            headers = @Header(name = "WWW-Authenticate", schema = @Schema(example = "Bearer")),
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "403", description = "요청자의 Ranch 역할이 MEMBER임",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "404", description = "접근할 수 있는 Ranch 또는 대상 팀원이 없음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "409", description = "마지막 OWNER를 MEMBER로 변경할 수 없음",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "415", description = "지원하지 않는 요청 본문 형식",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @ApiResponse(responseCode = "500", description = "내부 처리 오류",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = GlobalResponse.class)))
    @SecurityRequirement(name = "bearerAuth")
    @PatchMapping(value = "/{ranchId}/members/{memberId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<GlobalResponse<RanchMemberRoleResDto>> updateRanchMemberRole(
            @Parameter(hidden = true) @AuthenticationPrincipal Long requesterId,
            @Parameter(description = "대상 Ranch ID", required = true)
            @PathVariable("ranchId") @Positive Long ranchId,
            @Parameter(description = "권한을 변경할 Skillherd 회원 ID", required = true)
            @PathVariable("memberId") @Positive Long targetMemberId,
            @Valid @RequestBody RanchMemberRoleUpdateReqDto request
    );
}

package com.skillherdbe.domain.ranchinvitation.service;

import com.skillherdbe.domain.ranch.entity.Ranch;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.domain.ranch.repository.MemberRanchRepository;
import com.skillherdbe.domain.ranch.repository.RanchRepository;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationUnreadCountResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInviteCandidatesResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchReceivedInvitationResDto;
import com.skillherdbe.domain.ranchinvitation.mapper.RanchInvitationMapper;
import com.skillherdbe.domain.ranchinvitation.repository.RanchInvitationDecisionRecipientRow;
import com.skillherdbe.domain.ranchinvitation.repository.RanchInvitationRepository;
import com.skillherdbe.domain.ranchinvitation.repository.RanchInviteCandidateReadRepository;
import com.skillherdbe.domain.ranchinvitation.repository.RanchInviteCandidateRow;
import com.skillherdbe.domain.ranchinvitation.repository.RanchReceivedInvitationReadRepository;
import com.skillherdbe.domain.ranchinvitation.repository.RanchReceivedInvitationRow;
import com.skillherdbe.global.entity.UtcLocalDateTimeConverter;
import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import com.skillherdbe.global.response.GlobalSliceResponse;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class RanchInvitationQueryService {

    private final RanchInviteCandidateReadRepository candidateRepository;
    private final RanchReceivedInvitationReadRepository receivedInvitationRepository;
    private final RanchInvitationRepository invitationRepository;
    private final RanchRepository ranchRepository;
    private final MemberRanchRepository memberRanchRepository;
    private final RanchInvitationMapper invitationMapper;
    private final Clock clock;

    /**
     * 일괄 초대 요청자의 OWNER 권한과 Ranch에 연결된 GitHub 저장소를 확인한다.
     * @param requesterId 인증된 Skillherd 회원 ID
     * @param ranchId 초대를 생성할 Ranch ID
     * @return 연결된 GitHub 저장소 ID
     */
    @Transactional(readOnly = true)
    public String findOwnedRanchRepositoryId(Long requesterId, Long ranchId) {
        log.info("[RanchInvitationQueryService] 일괄 초대 저장소 확인 | findOwnedRanchRepositoryId() - START | ranchId: {}",
                ranchId);

        /*
         * 1. GitHub를 호출하기 전에 Ranch와 요청자의 OWNER 권한을 확인한다.
         */
        Ranch ranch = ranchRepository.findById(ranchId)
                .orElseThrow(() -> new CustomException(CommonErrorCode.NOT_FOUND));
        RanchRole role = memberRanchRepository.findRoleByRanchIdAndMemberId(ranchId, requesterId)
                .orElseThrow(() -> new CustomException(CommonErrorCode.NOT_FOUND));
        if (role != RanchRole.OWNER) {
            throw new CustomException(CommonErrorCode.FORBIDDEN);
        }

        log.info("[RanchInvitationQueryService] 일괄 초대 저장소 확인 | findOwnedRanchRepositoryId() - END | ranchId: {}",
                ranchId);
        return ranch.getGithubRepositoryId();
    }

    /**
     * 대상 Ranch의 OWNER가 GitHub 사용자명으로 초대 후보를 검색한다.
     * @param requesterId 인증된 Skillherd 회원 ID
     * @param ranchId 초대 대상 Ranch ID
     * @param githubLogin 검색할 GitHub 사용자명
     * @return 아직 Ranch에 참여하지 않은 초대 후보 목록
     */
    @Transactional(readOnly = true)
    public RanchInviteCandidatesResDto searchInviteCandidates(Long requesterId, Long ranchId, String githubLogin) {
        log.info("[RanchInvitationQueryService] 초대 후보 검색 | searchInviteCandidates() - START | ranchId: {}", ranchId);

        /*
         * 1. 후보 조회와 요청자 권한 확인
         * 요청자의 역할과 후보를 한 번에 조회해 같은 시점의 Ranch 참여 관계를 읽는다.
         */
        String keyword = githubLogin.strip().toLowerCase(Locale.ROOT);
        List<RanchInviteCandidateRow> rows = candidateRepository.findCandidates(requesterId, ranchId, RanchRole.OWNER,
                keyword);
        if (rows.isEmpty()) {
            throw new CustomException(CommonErrorCode.NOT_FOUND);
        }
        if (rows.getFirst().requesterRole() != RanchRole.OWNER) {
            throw new CustomException(CommonErrorCode.FORBIDDEN);
        }

        /*
         * 2. 후보 응답 생성
         * LEFT JOIN으로 candidate ID가 비어 있는 행은 요청자 역할 확인에 사용하고, 응답에는 조회된 후보를 담는다.
         */
        List<RanchInviteCandidateRow> candidates = rows.stream().filter(row -> row.memberId() != null).toList();
        RanchInviteCandidatesResDto result = invitationMapper.toInviteCandidatesResDto(candidates);

        log.info("[RanchInvitationQueryService] 초대 후보 검색 | searchInviteCandidates() - END | candidateCount: {}",
                result.candidates().size());
        return result;
    }

    /**
     * 로그인 회원의 받은 초대 목록 조건을 만족하는 안 읽은 초대 개수를 조회한다.
     * @param memberId 인증된 초대 대상 회원 ID
     * @return 안 읽은 Ranch 초대 개수
     */
    @Transactional(readOnly = true)
    public RanchInvitationUnreadCountResDto getUnreadInvitationCount(Long memberId) {
        log.info("[RanchInvitationQueryService] 안 읽은 초대 개수 조회 | getUnreadInvitationCount() - START | memberId: {}",
                memberId);

        /* 1. 받은 초대 목록과 같은 UTC 기준 시각으로 유효한 미열람 초대를 집계한다. */
        LocalDateTime now = UtcLocalDateTimeConverter.nowTruncatedToMicros(clock);
        long unreadCount = receivedInvitationRepository.countUnreadInvitations(memberId, now);

        log.info("[RanchInvitationQueryService] 안 읽은 초대 개수 조회 | getUnreadInvitationCount() - END | unreadCount: {}",
                unreadCount);
        return RanchInvitationUnreadCountResDto.create(unreadCount);
    }

    /**
     * 이미 처리된 초대에서 수락·거절 알림에 필요한 발신자와 표시 정보를 조회한다.
     * @param invitationId 수락 또는 거절한 초대 ID
     * @return 알림 대상과 표시 정보
     */
    @Transactional(readOnly = true)
    public Optional<RanchInvitationDecisionRecipientRow> findDecisionRecipient(Long invitationId) {
        log.info("[RanchInvitationQueryService] 초대 결과 알림 대상 조회 | findDecisionRecipient() - START | invitationId: {}",
                invitationId);

        /* 1. 발신자 ID와 초대 대상자의 표시 정보를 한 번에 읽는다. */
        Optional<RanchInvitationDecisionRecipientRow> recipient = invitationRepository.findDecisionRecipient(invitationId);

        log.info("[RanchInvitationQueryService] 초대 결과 알림 대상 조회 | findDecisionRecipient() - END | found: {}",
                recipient.isPresent());
        return recipient;
    }

    /**
     * 로그인 회원이 받은 Ranch 초대의 요청 페이지를 조회한다.
     * @param memberId 인증된 초대 대상 회원 ID
     * @param page 1부터 시작하는 페이지 번호
     * @param size 페이지당 최대 초대 수
     * @return 받은 초대 목록과 다음 페이지 유무
     */
    @Transactional(readOnly = true)
    public GlobalSliceResponse<RanchReceivedInvitationResDto> listReceivedInvitations(Long memberId, int page, int size) {
        log.info("[RanchInvitationQueryService] 받은 초대 조회 | listReceivedInvitations() - START | memberId: {}, page: {}, size: {}",
                memberId, page, size);

        /*
         * 1. 페이지 번호를 변환하고 JPA가 지원하는 조회 오프셋 범위를 확인한다.
         */
        PageRequest pageable = PageRequest.of(page - 1, size);
        if (pageable.getOffset() > Integer.MAX_VALUE) {
            throw new CustomException(CommonErrorCode.INVALID_REQUEST);
        }

        /*
         * 2. UTC 기준 시각을 한 번 읽어 DB의 마이크로초 정밀도에 맞춘 뒤 페이지를 조회한다.
         */
        LocalDateTime now = UtcLocalDateTimeConverter.nowTruncatedToMicros(clock);
        Slice<RanchReceivedInvitationRow> invitations = receivedInvitationRepository.findReceivedInvitations(
                memberId, now, pageable);
        GlobalSliceResponse<RanchReceivedInvitationResDto> result =
                GlobalSliceResponse.of(invitations, invitationMapper::toReceivedInvitationResDto);

        log.info("[RanchInvitationQueryService] 받은 초대 조회 | listReceivedInvitations() - END | invitationCount: {}, hasNext: {}",
                result.content().size(), result.hasNext());
        return result;
    }
}

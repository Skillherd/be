package com.skillherdbe.domain.ranchinvitation.service;

import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInviteCandidatesResDto;
import com.skillherdbe.domain.ranchinvitation.mapper.RanchInvitationMapper;
import com.skillherdbe.domain.ranchinvitation.repository.RanchInviteCandidateReadRepository;
import com.skillherdbe.domain.ranchinvitation.repository.RanchInviteCandidateRow;
import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class RanchInvitationQueryService {

    private final RanchInviteCandidateReadRepository candidateRepository;
    private final RanchInvitationMapper invitationMapper;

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
}

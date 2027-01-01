package com.skillherdbe.domain.ranchinvitation.service;

import com.skillherdbe.domain.github.service.GithubRepositoryService;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationBatchCreateResDto;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class RanchInvitationBatchService {

    private final RanchInvitationQueryService invitationQueryService;
    private final GithubRepositoryService githubRepositoryService;
    private final RanchInvitationWriteService invitationWriteService;

    /**
     * 연결 저장소의 직접 협업자를 조회하고 초대 가능한 Skillherd 회원을 일괄 초대한다.
     * @param requesterId 인증된 Skillherd 회원 ID
     * @param ranchId 초대를 생성할 Ranch ID
     * @return 생성한 초대 목록과 협업자 분류 집계
     */
    public RanchInvitationBatchCreateResDto importCollaborators(Long requesterId, Long ranchId) {
        log.info("[RanchInvitationBatchService] GitHub 협업자 일괄 초대 | importCollaborators() - START | ranchId: {}",
                ranchId);

        /*
         * 1. 짧은 권한 조회가 끝난 뒤 Ranch 행을 잠그기 전에 GitHub 조회를 완료한다.
         */
        String githubRepositoryId = invitationQueryService.findOwnedRanchRepositoryId(requesterId, ranchId);
        Set<Long> githubIds = githubRepositoryService.listCollaboratorGithubIds(githubRepositoryId);

        /*
         * 2. 별도 쓰기 트랜잭션에서 OWNER 권한과 현재 참여 상태를 기준으로 초대한다.
         */
        RanchInvitationBatchCreateResDto result = invitationWriteService.createBatchInvitation(
                requesterId, ranchId, githubRepositoryId, githubIds);
        log.info("[RanchInvitationBatchService] GitHub 협업자 일괄 초대 | importCollaborators() - END | created: {}",
                result.counts().created());
        return result;
    }
}

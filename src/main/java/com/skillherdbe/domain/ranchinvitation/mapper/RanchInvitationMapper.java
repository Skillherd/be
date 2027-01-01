package com.skillherdbe.domain.ranchinvitation.mapper;

import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationAcceptResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationBatchCreateResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationCreateResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationRefuseResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationWatchResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInviteCandidatesResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInviteCandidatesResDto.Candidate;
import com.skillherdbe.domain.ranchinvitation.dto.RanchReceivedInvitationResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchReceivedInvitationResDto.InviterSummary;
import com.skillherdbe.domain.ranchinvitation.dto.RanchReceivedInvitationResDto.RanchSummary;
import com.skillherdbe.domain.ranchinvitation.entity.RanchInvitation;
import com.skillherdbe.domain.ranchinvitation.repository.RanchInviteCandidateRow;
import com.skillherdbe.domain.ranchinvitation.repository.RanchReceivedInvitationRow;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class RanchInvitationMapper {

    /**
     * 생성한 Ranch 초대 레코드를 API 응답으로 변환한다.
     * @param invitation 저장된 Ranch 초대
     * @return 초대 식별자, 참여자, 역할, 시각과 상태를 담은 응답
     */
    public RanchInvitationCreateResDto toCreateResDto(RanchInvitation invitation) {
        return RanchInvitationCreateResDto.builder()
                .invitationId(invitation.getId())
                .ranchId(invitation.getRanch().getId())
                .invitedByMemberId(invitation.getInvitedBy().getId())
                .targetMemberId(invitation.getTargetMember().getId())
                .role(invitation.getRole())
                .createdAt(invitation.getCreatedAt())
                .expiresAt(invitation.getExpiresAt())
                .isWatched(invitation.isWatched())
                .watchedAt(invitation.getWatchedAt())
                .isAccepted(invitation.isAccepted())
                .acceptedAt(invitation.getAcceptedAt())
                .isRefused(invitation.isRefused())
                .refusedAt(invitation.getRefusedAt())
                .build();
    }

    /**
     * 일괄 생성한 각 초대를 단건 생성과 같은 응답으로 변환하고 제외된 대상을 집계한다.
     * @param invitations 일괄 저장한 초대
     * @param alreadyMembers 이미 Ranch에 참여 중인 회원 수
     * @param alreadyInvited 수락 가능한 초대를 이미 받은 회원 수
     * @param unregistered Skillherd 미가입 계정 수
     * @return 초대 행 목록과 Contributor 분류 집계
     */
    public RanchInvitationBatchCreateResDto toBatchCreateResDto(
            List<RanchInvitation> invitations, int alreadyMembers, int alreadyInvited, int unregistered
    ) {
        List<RanchInvitationCreateResDto> created = invitations.stream().map(this::toCreateResDto).toList();
        return RanchInvitationBatchCreateResDto.create(created, alreadyMembers, alreadyInvited, unregistered);
    }

    /**
     * 초대의 읽음 상태와 최초 조회 시각을 API 응답으로 변환한다.
     * @param invitation 읽음 처리한 Ranch 초대
     * @return 초대 ID와 읽음 상태를 담은 응답
     */
    public RanchInvitationWatchResDto toWatchResDto(RanchInvitation invitation) {
        return RanchInvitationWatchResDto.create(invitation.getId(), invitation.isWatched(), invitation.getWatchedAt());
    }

    /**
     * 최초 수락 시각과 현재 Ranch 역할을 API 응답으로 변환한다.
     * @param invitation 수락한 Ranch 초대
     * @param role 회원의 현재 Ranch 역할
     * @return 초대 수락 응답
     */
    public RanchInvitationAcceptResDto toAcceptResDto(RanchInvitation invitation, RanchRole role) {
        return RanchInvitationAcceptResDto.create(invitation.getId(), invitation.getRanch().getId(),
                invitation.getTargetMember().getId(), role, invitation.getAcceptedAt());
    }

    /**
     * 최초 거절 시각을 API 응답으로 변환한다.
     * @param invitation 거절한 Ranch 초대
     * @return 초대 거절 응답
     */
    public RanchInvitationRefuseResDto toRefuseResDto(RanchInvitation invitation) {
        return RanchInvitationRefuseResDto.create(invitation.getId(), invitation.getRefusedAt());
    }

    /**
     * 초대 후보 조회 행을 후보 목록 응답으로 변환한다.
     * @param rows 초대할 회원이 포함된 조회 행
     * @return 초대 후보 목록
     */
    public RanchInviteCandidatesResDto toInviteCandidatesResDto(List<RanchInviteCandidateRow> rows) {
        List<Candidate> candidates = rows.stream()
                .map(row -> new Candidate(row.memberId(), row.githubLogin(), row.name(), row.avatarUrl(), row.publicEmail()))
                .toList();
        return RanchInviteCandidatesResDto.builder().candidates(candidates).build();
    }

    /**
     * 받은 초대 조회 행을 Ranch와 발신자 정보가 포함된 목록 응답 항목으로 변환한다.
     * @param row 받은 초대 조회 행
     * @return 초대 기본 정보와 읽음·거절 상태를 담은 목록 항목
     */
    public RanchReceivedInvitationResDto toReceivedInvitationResDto(RanchReceivedInvitationRow row) {
        return RanchReceivedInvitationResDto.builder()
                .invitationId(row.invitationId())
                .ranch(new RanchSummary(row.ranchId(), row.ranchName(), row.ranchDescription()))
                .invitedBy(new InviterSummary(row.invitedByMemberId(), row.invitedByGithubLogin(), row.invitedByName()))
                .role(row.role())
                .createdAt(row.createdAt())
                .expiresAt(row.expiresAt())
                .isWatched(row.watched())
                .watchedAt(row.watchedAt())
                .isRefused(row.refused())
                .refusedAt(row.refusedAt())
                .build();
    }
}

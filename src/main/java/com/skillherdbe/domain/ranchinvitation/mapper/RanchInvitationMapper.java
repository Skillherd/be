package com.skillherdbe.domain.ranchinvitation.mapper;

import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationCreateResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInviteCandidatesResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInviteCandidatesResDto.Candidate;
import com.skillherdbe.domain.ranchinvitation.entity.RanchInvitation;
import com.skillherdbe.domain.ranchinvitation.repository.RanchInviteCandidateRow;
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
}

package com.skillherdbe.domain.ranchinvitation.service;

import com.skillherdbe.domain.member.entity.Member;
import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.domain.ranch.entity.MemberRanch;
import com.skillherdbe.domain.ranch.entity.Ranch;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.domain.ranch.repository.MemberRanchRepository;
import com.skillherdbe.domain.ranch.service.RanchWriteService;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationAcceptResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationBatchCreateResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationCreateReqDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationCreateResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationRefuseResDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationWatchResDto;
import com.skillherdbe.domain.ranchinvitation.entity.RanchInvitation;
import com.skillherdbe.domain.ranchinvitation.exception.RanchInvitationErrorCode;
import com.skillherdbe.domain.ranchinvitation.mapper.RanchInvitationMapper;
import com.skillherdbe.domain.ranchinvitation.repository.RanchInvitationAccessRow;
import com.skillherdbe.domain.ranchinvitation.repository.RanchInvitationRepository;
import com.skillherdbe.global.entity.UtcLocalDateTimeConverter;
import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class RanchInvitationWriteService {

    private final RanchWriteService ranchWriteService;
    private final MemberRepository memberRepository;
    private final MemberRanchRepository memberRanchRepository;
    private final RanchInvitationRepository invitationRepository;
    private final RanchInvitationMapper invitationMapper;
    private final Clock clock;

    /**
     * Ranch 행을 잠근 상태에서 OWNER 권한과 대상의 참여 및 초대 상태를 확인하고 초대를 생성한다.
     * @param requesterId 인증된 Skillherd 회원 ID
     * @param ranchId 초대를 생성할 Ranch ID
     * @param request 부여할 역할과 초대 대상 회원 ID
     * @return 새 초대의 정보
     */
    @Transactional
    public RanchInvitationCreateResDto createInvitation(Long requesterId, Long ranchId,
            RanchInvitationCreateReqDto request) {
        log.info("[RanchInvitationWriteService] Ranch 초대 생성 | createInvitation() - START | ranchId: {}, targetMemberId: {}",
                ranchId, request.targetMemberId());

        /*
         * 1. Ranch 행을 잠근 뒤 요청자의 현재 OWNER 권한과 대상 회원을 확인한다.
         */
        Ranch ranch = ranchWriteService.findOwnedRanchForUpdate(requesterId, ranchId);
        Long targetMemberId = request.targetMemberId();
        Member targetMember = memberRepository.findById(targetMemberId)
                .orElseThrow(() -> new CustomException(CommonErrorCode.NOT_FOUND));

        /*
         * 2. 락을 유지하면서 기존 참여 또는 유효한 미처리 초대가 있는지 확인한다.
         *    같은 시각을 만료 판정과 생성에 사용하고 DB의 마이크로초 정밀도에 맞춘다.
         */
        if (memberRanchRepository.findRoleByRanchIdAndMemberId(ranchId, targetMemberId).isPresent()) {
            throw new CustomException(CommonErrorCode.CONFLICT);
        }
        LocalDateTime now = UtcLocalDateTimeConverter.nowTruncatedToMicros(clock);
        // 수락과 거절도 같은 Ranch 행을 잠그므로 락을 획득한 뒤 기존 초대 상태를 조회한다.
        if (invitationRepository.existsByRanch_IdAndTargetMember_IdAndAcceptedFalseAndRefusedFalseAndExpiresAtAfter(
                ranchId, targetMemberId, now)) {
            throw new CustomException(CommonErrorCode.CONFLICT);
        }

        /*
         * 3. 인증된 요청자를 초대자로 기록하고 저장된 레코드를 응답으로 변환한다.
         */
        Member inviter = memberRepository.getReferenceById(requesterId);
        RanchInvitation invitation = invitationRepository.save(
                RanchInvitation.create(ranch, inviter, targetMember, request.role(), now));
        RanchInvitationCreateResDto result = invitationMapper.toCreateResDto(invitation);

        log.info("[RanchInvitationWriteService] Ranch 초대 생성 | createInvitation() - END | invitationId: {}",
                result.invitationId());
        return result;
    }

    /**
     * Ranch 행을 잠그고 현재 멤버십과 유효한 초대를 확인해 신규 초대 대상에게 초대를 생성한다.
     * @param requesterId 인증된 Skillherd 회원 ID
     * @param ranchId 초대 대상 Ranch ID
     * @param githubRepositoryId 협업자 조회에 사용한 GitHub 저장소 ID
     * @param collaboratorGithubIds GitHub에서 조회한 직접 협업자 계정 ID 집합
     * @return 생성한 초대 목록과 협업자 분류 집계
     */
    @Transactional
    public RanchInvitationBatchCreateResDto createBatchInvitation(
            Long requesterId, Long ranchId, String githubRepositoryId, Set<Long> collaboratorGithubIds
    ) {
        log.info("[RanchInvitationWriteService] Ranch 초대 일괄 생성 | createBatchInvitation() - START | ranchId: {}",
                ranchId);

        /*
         * 1. Ranch 행을 잠그고 GitHub 조회 이후의 OWNER 권한과 저장소 연결을 확인한다.
         */
        Ranch ranch = ranchWriteService.findOwnedRanchForUpdate(requesterId, ranchId);
        if (!Objects.equals(ranch.getGithubRepositoryId(), githubRepositoryId)) {
            throw new CustomException(CommonErrorCode.CONFLICT);
        }
        LocalDateTime now = UtcLocalDateTimeConverter.nowTruncatedToMicros(clock);

        /*
         * 2. 가입한 협업자를 현재 팀원, 유효한 초대를 받은 회원, 새 초대 대상으로 분류한다.
         */
        List<Member> collaborators = collaboratorGithubIds.isEmpty()
                ? List.of() : memberRepository.findAllByGithubIdIn(collaboratorGithubIds);
        List<Long> collaboratorMemberIds = collaborators.stream().map(Member::getId).toList();
        Set<Long> alreadyMembers = collaboratorMemberIds.isEmpty()
                ? Set.of() : memberRanchRepository.findExistingMemberIds(ranchId, collaboratorMemberIds);
        List<Member> nonMembers = collaborators.stream()
                .filter(member -> !alreadyMembers.contains(member.getId())).toList();
        List<Long> nonMemberIds = nonMembers.stream().map(Member::getId).toList();
        Set<Long> alreadyInvited = nonMemberIds.isEmpty()
                ? Set.of() : invitationRepository.findPendingTargetMemberIds(ranchId, nonMemberIds, now);
        List<Member> targets = nonMembers.stream().filter(member -> !alreadyInvited.contains(member.getId())).toList();

        /*
         * 3. MEMBER 초대를 한 트랜잭션에서 저장하고 단건 생성과 같은 행 정보로 응답한다.
         */
        List<RanchInvitation> created = List.of();
        if (!targets.isEmpty()) {
            Member inviter = memberRepository.getReferenceById(requesterId);
            List<RanchInvitation> invitations = targets.stream()
                    .map(target -> RanchInvitation.create(ranch, inviter, target, RanchRole.MEMBER, now)).toList();
            created = invitationRepository.saveAll(invitations);
        }
        int unregistered = collaboratorGithubIds.size() - collaborators.size();
        RanchInvitationBatchCreateResDto result = invitationMapper.toBatchCreateResDto(
                created, alreadyMembers.size(), alreadyInvited.size(), unregistered);

        log.info("[RanchInvitationWriteService] Ranch 초대 일괄 생성 | createBatchInvitation() - END | created: {}",
                result.counts().created());
        return result;
    }

    /**
     * 초대 대상 회원의 최초 조회 시각을 기록하고 재조회 시 같은 시각을 반환한다.
     * @param memberId 인증된 Skillherd 회원 ID
     * @param invitationId 읽음 처리할 초대 ID
     * @return 초대 ID와 읽음 상태 및 최초 조회 시각
     */
    @Transactional
    public RanchInvitationWatchResDto watchInvitation(Long memberId, Long invitationId) {
        log.info("[RanchInvitationWriteService] Ranch 초대 읽음 처리 | watchInvitation() - START | invitationId: {}",
                invitationId);

        /*
         * 1. Ranch 행을 잠근 뒤 읽음 처리하고 최초 조회 시각을 응답에 담는다.
         */
        RanchInvitation invitation = findTargetInvitationForUpdate(memberId, invitationId);
        invitation.markWatched(UtcLocalDateTimeConverter.nowTruncatedToMicros(clock));
        RanchInvitationWatchResDto result = invitationMapper.toWatchResDto(invitation);

        log.info("[RanchInvitationWriteService] Ranch 초대 읽음 처리 | watchInvitation() - END | invitationId: {}",
                result.invitationId());
        return result;
    }

    /**
     * 초대 대상 회원을 Ranch에 등록하고 수락 시각을 반환한다.
     * 재요청 시 현재 Ranch 역할과 최초 수락 시각을 반환한다.
     * @param memberId 인증된 Skillherd 회원 ID
     * @param invitationId 수락할 초대 ID
     * @return 수락 시각, Ranch 참여 정보와 최초 상태 변경 여부
     */
    @Transactional
    public RanchInvitationDecisionResult<RanchInvitationAcceptResDto> acceptInvitation(Long memberId, Long invitationId) {
        log.info("[RanchInvitationWriteService] Ranch 초대 수락 | acceptInvitation() - START | invitationId: {}",
                invitationId);

        /*
         * 1. Ranch 행을 잠근 뒤 초대 상태와 대상 회원의 현재 참여 여부를 확인한다.
         */
        RanchInvitation invitation = findTargetInvitationForUpdate(memberId, invitationId);
        if (invitation.isRefused()) {
            throw new CustomException(RanchInvitationErrorCode.ALREADY_PROCESSED);
        }
        Long ranchId = invitation.getRanch().getId();
        Optional<RanchRole> currentRole = memberRanchRepository.findRoleByRanchIdAndMemberId(ranchId, memberId);

        /*
         * 2. 최초 수락만 멤버십을 등록한다. 이미 수락한 초대는 현재 참여 정보와 최초 수락 시각을 반환한다.
         */
        boolean alreadyAccepted = invitation.isAccepted();
        RanchRole role;
        if (alreadyAccepted) {
            role = currentRole.orElseThrow(() -> new CustomException(CommonErrorCode.CONFLICT));
        } else {
            LocalDateTime now = UtcLocalDateTimeConverter.nowTruncatedToMicros(clock);
            validateInvitationNotExpired(invitation, now);
            if (currentRole.isPresent()) {
                throw new CustomException(CommonErrorCode.CONFLICT);
            }
            invitation.markAccepted(now);
            MemberRanch membership = memberRanchRepository.save(
                    MemberRanch.create(invitation.getRanch(), invitation.getTargetMember(), invitation.getRole()));
            role = membership.getRole();
        }
        RanchInvitationAcceptResDto result = invitationMapper.toAcceptResDto(invitation, role);

        log.info("[RanchInvitationWriteService] Ranch 초대 수락 | acceptInvitation() - END | invitationId: {}",
                result.invitationId());
        return new RanchInvitationDecisionResult<>(result, !alreadyAccepted);
    }

    /**
     * 초대 대상 회원의 최초 거절 시각을 기록하고 재요청 시 같은 시각을 반환한다.
     * @param memberId 인증된 Skillherd 회원 ID
     * @param invitationId 거절할 초대 ID
     * @return 초대 ID, 최초 거절 시각과 최초 상태 변경 여부
     */
    @Transactional
    public RanchInvitationDecisionResult<RanchInvitationRefuseResDto> refuseInvitation(Long memberId, Long invitationId) {
        log.info("[RanchInvitationWriteService] Ranch 초대 거절 | refuseInvitation() - START | invitationId: {}",
                invitationId);

        /*
         * 1. 수락과 같은 Ranch 행을 잠그고 먼저 확정된 상태를 확인한다.
         */
        RanchInvitation invitation = findTargetInvitationForUpdate(memberId, invitationId);
        if (invitation.isAccepted()) {
            throw new CustomException(RanchInvitationErrorCode.ALREADY_PROCESSED);
        }

        /*
         * 2. 최초 거절에만 만료 조건을 적용하고 거절 시각을 기록한다.
         */
        boolean alreadyRefused = invitation.isRefused();
        if (!alreadyRefused) {
            LocalDateTime now = UtcLocalDateTimeConverter.nowTruncatedToMicros(clock);
            validateInvitationNotExpired(invitation, now);
            invitation.markRefused(now);
        }
        RanchInvitationRefuseResDto result = invitationMapper.toRefuseResDto(invitation);

        log.info("[RanchInvitationWriteService] Ranch 초대 거절 | refuseInvitation() - END | invitationId: {}",
                result.invitationId());
        return new RanchInvitationDecisionResult<>(result, !alreadyRefused);
    }

    /**
     * 초대 대상을 확인하고 Ranch 행 락을 획득한 뒤 커밋된 초대 상태를 읽는다.
     * @param memberId 인증된 Skillherd 회원 ID
     * @param invitationId 처리할 초대 ID
     * @return Ranch 행이 잠긴 상태에서 조회한 초대
     */
    private RanchInvitation findTargetInvitationForUpdate(Long memberId, Long invitationId) {
        log.debug("[RanchInvitationWriteService] 초대 대상과 쓰기 락 확인 | findTargetInvitationForUpdate() - START | invitationId: {}",
                invitationId);

        /*
         * 1. 대상 확인에 필요한 ID를 먼저 읽고, 초대 엔티티는 락 획득 뒤 조회한다.
         */
        RanchInvitationAccessRow access = invitationRepository.findAccessByInvitationId(invitationId)
                .orElseThrow(() -> new CustomException(CommonErrorCode.NOT_FOUND));
        if (!access.targetMemberId().equals(memberId)) {
            throw new CustomException(CommonErrorCode.FORBIDDEN);
        }
        ranchWriteService.findRanchForUpdate(access.ranchId());
        RanchInvitation invitation = invitationRepository.findById(invitationId)
                .orElseThrow(() -> new CustomException(CommonErrorCode.NOT_FOUND));

        log.debug("[RanchInvitationWriteService] 초대 대상과 쓰기 락 확인 | findTargetInvitationForUpdate() - END | invitationId: {}",
                invitationId);
        return invitation;
    }

    /**
     * 최초 수락 또는 거절 시점이 초대 유효기간 안인지 확인한다.
     * @param invitation 처리할 Ranch 초대
     * @param now Ranch 행 락 획득 뒤 읽은 현재 시각
     */
    private void validateInvitationNotExpired(RanchInvitation invitation, LocalDateTime now) {
        log.debug("[RanchInvitationWriteService] 초대 만료 확인 | validateInvitationNotExpired() - START | invitationId: {}",
                invitation.getId());
        if (!invitation.getExpiresAt().isAfter(now)) {
            throw new CustomException(CommonErrorCode.CONFLICT);
        }
        log.debug("[RanchInvitationWriteService] 초대 만료 확인 | validateInvitationNotExpired() - END | invitationId: {}",
                invitation.getId());
    }
}

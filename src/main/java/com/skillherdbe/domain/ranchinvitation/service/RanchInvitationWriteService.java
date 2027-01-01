package com.skillherdbe.domain.ranchinvitation.service;

import com.skillherdbe.domain.member.entity.Member;
import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.domain.ranch.entity.Ranch;
import com.skillherdbe.domain.ranch.repository.MemberRanchRepository;
import com.skillherdbe.domain.ranch.service.RanchWriteService;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationCreateReqDto;
import com.skillherdbe.domain.ranchinvitation.dto.RanchInvitationCreateResDto;
import com.skillherdbe.domain.ranchinvitation.entity.RanchInvitation;
import com.skillherdbe.domain.ranchinvitation.mapper.RanchInvitationMapper;
import com.skillherdbe.domain.ranchinvitation.repository.RanchInvitationRepository;
import com.skillherdbe.global.entity.UtcLocalDateTimeConverter;
import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import java.time.Clock;
import java.time.LocalDateTime;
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
         * 2. 락을 유지하면서 기존 참여 또는 유효한 미수락 초대가 있는지 확인한다.
         *    같은 시각을 만료 판정과 생성에 사용하고 DB의 마이크로초 정밀도에 맞춘다.
         */
        if (memberRanchRepository.findRoleByRanchIdAndMemberId(ranchId, targetMemberId).isPresent()) {
            throw new CustomException(CommonErrorCode.CONFLICT);
        }
        LocalDateTime now = UtcLocalDateTimeConverter.nowTruncatedToMicros(clock);
        // 초대 수락 api에도 Ranch Row Lock을 걸거라서 PostgreSQL의 READ COMMITTED로 인한 영속성 컨텍스트와의 불일치는 걱정하지 않아도 된다.
        if (invitationRepository.existsByRanch_IdAndTargetMember_IdAndAcceptedFalseAndExpiresAtAfter(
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
}

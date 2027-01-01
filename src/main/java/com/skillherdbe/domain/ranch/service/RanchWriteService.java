package com.skillherdbe.domain.ranch.service;

import com.skillherdbe.domain.github.dto.GithubRepositoryResDto;
import com.skillherdbe.domain.member.entity.Member;
import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.domain.ranch.dto.RanchCreateReqDto;
import com.skillherdbe.domain.ranch.dto.RanchCreateResDto;
import com.skillherdbe.domain.ranch.dto.RanchMemberRoleResDto;
import com.skillherdbe.domain.ranch.dto.RanchMemberRoleUpdateReqDto;
import com.skillherdbe.domain.ranch.dto.RanchUpdateReqDto;
import com.skillherdbe.domain.ranch.dto.RanchUpdateResDto;
import com.skillherdbe.domain.ranch.entity.MemberRanch;
import com.skillherdbe.domain.ranch.entity.Ranch;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.domain.ranch.mapper.RanchMapper;
import com.skillherdbe.domain.ranch.repository.MemberRanchRepository;
import com.skillherdbe.domain.ranch.repository.RanchRepository;
import com.skillherdbe.domain.ranchinvitation.repository.RanchInvitationRepository;
import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class RanchWriteService {

    private final MemberRepository memberRepository;
    private final RanchRepository ranchRepository;
    private final MemberRanchRepository memberRanchRepository;
    private final RanchInvitationRepository ranchInvitationRepository;
    private final RanchMapper ranchMapper;

    /**
     * Ranch와 생성자의 OWNER 멤버십을 하나의 트랜잭션에서 저장한다.
     * @param memberId 생성자의 Skillherd 회원 ID
     * @param request Ranch 이름과 설명을 포함한 생성 요청
     * @param repository 접근 권한을 확인한 GitHub 저장소
     * @return 저장된 Ranch와 생성자의 역할
     */
    @Transactional
    public RanchCreateResDto saveWithOwner(Long memberId, RanchCreateReqDto request,
            GithubRepositoryResDto repository) {
        log.info("[RanchWriteService] Ranch 및 OWNER 멤버십 저장 | saveWithOwner() - START");

        // 1. 저장 트랜잭션에서 회원을 확인하고 GitHub 응답의 저장소 정보를 기록
        Member owner = memberRepository.findById(memberId)
                .orElseThrow(() -> new CustomException(CommonErrorCode.NOT_FOUND));
        Ranch ranch = ranchRepository.save(Ranch.builder()
                .name(request.name())
                .description(request.description())
                .githubRepositoryName(repository.fullName())
                .githubRepositoryId(Long.toString(repository.repositoryId()))
                .githubRepositoryUrl(repository.htmlUrl())
                .build());

        // 2. 생성자 멤버십을 저장하고 즉시 flush해 커밋 전에 DB 제약 위반을 확인한다.
        MemberRanch membership = memberRanchRepository.saveAndFlush(MemberRanch.createOwner(ranch, owner));
        RanchCreateResDto result = ranchMapper.toCreateResDto(ranch, membership);
        log.info("[RanchWriteService] Ranch 및 OWNER 멤버십 저장 | saveWithOwner() - END | ranchId: {}", ranch.getId());
        return result;
    }

    /**
     * OWNER가 참여 중인 Ranch에 쓰기 락을 걸고 이름을 수정한다.
     * @param memberId 인증된 Skillherd 회원 ID
     * @param ranchId 수정할 Ranch ID
     * @param request 변경할 Ranch 이름
     * @return 새 이름과 갱신된 수정 시각
     */
    @Transactional
    public RanchUpdateResDto updateRanch(Long memberId, Long ranchId, RanchUpdateReqDto request) {
        log.info("[RanchWriteService] Ranch 이름 수정 | updateRanch() - START | ranchId: {}", ranchId);

        // 1. Ranch 행을 잠근 상태에서 요청자의 OWNER 멤버십을 확인한다.
        Ranch ranch = findOwnedRanchForUpdate(memberId, ranchId);
        // 2. 이름을 수정하고 Auditing의 수정 시각을 응답에 반영한다.
        ranch.rename(request.name());
        ranchRepository.flush();
        RanchUpdateResDto result = ranchMapper.toUpdateResDto(ranch, RanchRole.OWNER);

        log.info("[RanchWriteService] Ranch 이름 수정 | updateRanch() - END | ranchId: {}", ranchId);
        return result;
    }

    /**
     * OWNER가 참여 중인 Ranch와 하위 레코드를 한 트랜잭션에서 삭제한다.
     * @param memberId 인증된 Skillherd 회원 ID
     * @param ranchId 삭제할 Ranch ID
     */
    @Transactional
    public void deleteRanch(Long memberId, Long ranchId) {
        log.info("[RanchWriteService] Ranch 삭제 | deleteRanch() - START | ranchId: {}", ranchId);

        // 1. Ranch 행을 잠근 상태에서 요청자의 OWNER 멤버십을 확인한다.
        Ranch ranch = findOwnedRanchForUpdate(memberId, ranchId);

        // TODO Skill Inspection: PENDING 또는 RUNNING 검사가 있으면 409를 반환하고, 종료된 검사와 하위 데이터를 정리한다.
        // TODO Skill: Ranch 소유 공통 Skill과 하위 데이터를 FK 의존 순서에 맞춰 삭제한다.
        // 2. FK로 연결된 초대와 멤버십을 먼저 지운 뒤 Ranch를 삭제한다.
        ranchInvitationRepository.deleteAllByRanchId(ranchId);
        memberRanchRepository.deleteAllByRanchId(ranchId);
        ranchRepository.delete(ranch);

        log.info("[RanchWriteService] Ranch 삭제 | deleteRanch() - END | ranchId: {}", ranchId);
    }

    /**
     * OWNER가 요청한 팀원의 멤버십을 제외한다.
     * @param requesterId 인증된 Skillherd 회원 ID
     * @param ranchId 대상 Ranch ID
     * @param targetMemberId 제외할 Skillherd 회원 ID
     */
    @Transactional
    public void removeRanchMember(Long requesterId, Long ranchId, Long targetMemberId) {
        log.info("[RanchWriteService] Ranch 팀원 제외 | removeRanchMember() - START | ranchId: {}, memberId: {}",
                ranchId, targetMemberId);

        // Ranch 행이 잠긴 상태에서 요청자와 대상의 멤버십을 확인한 뒤 제외한다.
        MemberRanch membership = findRanchMemberForUpdate(requesterId, ranchId, targetMemberId);
        validateOwnerRemains(ranchId, membership.getRole());
        memberRanchRepository.delete(membership);

        log.info("[RanchWriteService] Ranch 팀원 제외 | removeRanchMember() - END | ranchId: {}, memberId: {}",
                ranchId, targetMemberId);
    }

    /**
     * 팀원의 역할을 변경하고 현재 역할을 반환한다.
     * @param requesterId 인증된 Skillherd 회원 ID
     * @param ranchId 대상 Ranch ID
     * @param targetMemberId 역할을 변경할 Skillherd 회원 ID
     * @param request 부여할 Ranch 역할
     * @return 대상 팀원의 현재 역할
     */
    @Transactional
    public RanchMemberRoleResDto updateRanchMemberRole(
            Long requesterId, Long ranchId, Long targetMemberId, RanchMemberRoleUpdateReqDto request) {
        log.info("[RanchWriteService] Ranch 팀원 권한 변경 | updateRanchMemberRole() - START | ranchId: {}, memberId: {}",
                ranchId, targetMemberId);

        MemberRanch membership = findRanchMemberForUpdate(requesterId, ranchId, targetMemberId);
        if (membership.getRole() != request.role()) {
            validateOwnerRemains(ranchId, membership.getRole());
            membership.changeRole(request.role());
        }
        RanchMemberRoleResDto result = ranchMapper.toMemberRoleResDto(ranchId, targetMemberId, membership.getRole());

        log.info("[RanchWriteService] Ranch 팀원 권한 변경 | updateRanchMemberRole() - END | ranchId: {}, memberId: {}",
                ranchId, targetMemberId);
        return result;
    }

    /**
     * Ranch 쓰기 락을 획득하고 요청자 권한과 대상 멤버십을 확인한다.
     * @param requesterId 인증된 Skillherd 회원 ID
     * @param ranchId 쓰기 락을 획득할 Ranch ID
     * @param targetMemberId 변경 대상 Skillherd 회원 ID
     * @return 같은 Ranch의 대상 멤버십
     */
    private MemberRanch findRanchMemberForUpdate(Long requesterId, Long ranchId, Long targetMemberId) {
        findOwnedRanchForUpdate(requesterId, ranchId);
        return memberRanchRepository.findByRanchIdAndMemberId(ranchId, targetMemberId)
                .orElseThrow(() -> new CustomException(CommonErrorCode.NOT_FOUND));
    }

    /**
     * OWNER를 제외하거나 강등하기 전에 다른 OWNER가 남는지 검증한다.
     * @param ranchId 쓰기 락을 획득한 Ranch ID
     * @param targetRole 대상 팀원의 현재 역할
     */
    private void validateOwnerRemains(long ranchId, RanchRole targetRole) {
        if (targetRole == RanchRole.OWNER && memberRanchRepository.countByRanchIdAndRole(ranchId, RanchRole.OWNER) <= 1) {
            throw new CustomException(CommonErrorCode.CONFLICT);
        }
    }

    /**
     * Ranch 쓰기 락을 획득한 다음 요청자가 OWNER인지 검증한다.
     * 팀원 권한 변경도 같은 Ranch 행을 잠그므로, 락을 획득한 뒤 역할을 조회해 먼저 커밋된 권한 변경을 반영한다.
     * @param memberId 인증된 Skillherd 회원 ID
     * @param ranchId 쓰기 락을 획득할 Ranch ID
     * @return 요청자가 관리할 수 있는 Ranch
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Ranch findOwnedRanchForUpdate(Long memberId, Long ranchId) {
        log.debug("[RanchWriteService] Ranch 쓰기 권한 확인 | findOwnedRanchForUpdate() - START | ranchId: {}", ranchId);

        Ranch ranch = findRanchForUpdate(ranchId);
        RanchRole role = memberRanchRepository.findRoleByRanchIdAndMemberId(ranchId, memberId)
                .orElseThrow(() -> new CustomException(CommonErrorCode.NOT_FOUND));
        if (role != RanchRole.OWNER) {
            throw new CustomException(CommonErrorCode.FORBIDDEN);
        }

        log.debug("[RanchWriteService] Ranch 쓰기 권한 확인 | findOwnedRanchForUpdate() - END | ranchId: {}", ranchId);
        return ranch;
    }

    /**
     * 진행 중인 쓰기 트랜잭션에서 Ranch 행을 잠근다.
     * @param ranchId 쓰기 락을 획득할 Ranch ID
     * @return 쓰기 락을 획득한 Ranch
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Ranch findRanchForUpdate(Long ranchId) {
        log.debug("[RanchWriteService] Ranch 쓰기 락 획득 | findRanchForUpdate() - START | ranchId: {}", ranchId);
        Ranch ranch = ranchRepository.findByIdForUpdate(ranchId)
                .orElseThrow(() -> new CustomException(CommonErrorCode.NOT_FOUND));
        log.debug("[RanchWriteService] Ranch 쓰기 락 획득 | findRanchForUpdate() - END | ranchId: {}", ranchId);
        return ranch;
    }
}

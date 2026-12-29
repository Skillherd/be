package com.skillherdbe.domain.ranch.service;

import com.skillherdbe.domain.github.dto.GithubRepositoryResDto;
import com.skillherdbe.domain.github.service.GithubRepositoryService;
import com.skillherdbe.domain.member.entity.Member;
import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.domain.ranch.dto.RanchCreateReqDto;
import com.skillherdbe.domain.ranch.dto.RanchCreateResDto;
import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class RanchcreateService {

    private final MemberRepository memberRepository;
    private final GithubRepositoryService githubRepositoryService;
    private final RanchWriteService ranchWriteService;

    /**
     * 회원이 접근 가능한 GitHub 저장소를 확인하고 Ranch 생성을 요청한다.
     * @param memberId 인증된 Skillherd 회원 ID
     * @param request Ranch 이름, 설명, GitHub 저장소 ID
     * @return 생성된 Ranch와 생성자의 역할
     */
    public RanchCreateResDto createRanch(Long memberId, RanchCreateReqDto request) {
        log.info("[RanchcreateService] 저장소 확인 및 Ranch 생성 | createRanch() - START");

        // 1. 현재 회원과 GitHub App이 함께 접근할 수 있는 목록에서 선택 저장소 확인
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new CustomException(CommonErrorCode.NOT_FOUND));
        GithubRepositoryResDto repository = githubRepositoryService.findAccessibleRepositories(member).stream()
                .filter(accessible -> accessible.repositoryId() == request.repositoryId())
                .findFirst()
                .orElseThrow(() -> new CustomException(CommonErrorCode.NOT_FOUND));

        // 2. 권한이 확인된 저장소로 Ranch와 생성자의 멤버십 저장
        RanchCreateResDto result = ranchWriteService.saveWithOwner(memberId, request, repository);
        log.info("[RanchcreateService] 저장소 확인 및 Ranch 생성 | createRanch() - END | ranchId: {}", result.ranchId());
        return result;
    }
}

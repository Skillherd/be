package com.skillherdbe.domain.ranch.service;

import com.skillherdbe.domain.github.dto.GithubRepositoryResDto;
import com.skillherdbe.domain.member.entity.Member;
import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.domain.ranch.dto.RanchCreateReqDto;
import com.skillherdbe.domain.ranch.dto.RanchCreateResDto;
import com.skillherdbe.domain.ranch.entity.MemberRanch;
import com.skillherdbe.domain.ranch.entity.Ranch;
import com.skillherdbe.domain.ranch.mapper.RanchMapper;
import com.skillherdbe.domain.ranch.repository.MemberRanchRepository;
import com.skillherdbe.domain.ranch.repository.RanchRepository;
import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class RanchWriteService {

    private final MemberRepository memberRepository;
    private final RanchRepository ranchRepository;
    private final MemberRanchRepository memberRanchRepository;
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
}

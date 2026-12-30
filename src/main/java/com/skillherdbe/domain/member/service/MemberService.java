package com.skillherdbe.domain.member.service;

import com.skillherdbe.domain.member.dto.MemberProfileResDto;
import com.skillherdbe.domain.member.entity.Member;
import com.skillherdbe.domain.member.mapper.MemberMapper;
import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class MemberService {

    private final MemberRepository memberRepository;
    private final MemberMapper memberMapper;

    /**
     * 인증된 GitHub 계정의 회원을 생성하거나 기존 회원의 프로필을 갱신한다.
     * @param githubId GitHub 사용자 숫자 ID
     * @param githubLogin GitHub 사용자명
     * @param name GitHub 표시 이름
     * @param avatarUrl GitHub 프로필 이미지 주소
     * @param email GitHub 프로필 이메일
     * @return 생성하거나 갱신한 Skillherd 회원의 내부 ID
     */
    @Transactional
    public Long registerOrUpdateGithubMember(
            Long githubId, String githubLogin, String name, String avatarUrl, String email
    ) {
        log.info("[MemberService] GitHub 회원 저장 | registerOrUpdateGithubMember() - START");

        /*
         * 1. 회원 조회 및 프로필 반영
         * GitHub 숫자 ID로 기존 회원을 찾는다. 신규 회원은 DB 고유 제약으로 중복 생성을 막는다.
         */
        Optional<Member> existingMember = memberRepository.findByGithubId(githubId);
        Member member;
        if (existingMember.isPresent()) {
            member = existingMember.get();
            member.updateGithubProfile(githubLogin, name, avatarUrl, email);
        } else {
            Member newMember = Member.builder()
                    .githubId(githubId)
                    .githubLogin(githubLogin)
                    .name(name)
                    .avatarUrl(avatarUrl)
                    .email(email)
                    .build();
            member = memberRepository.saveAndFlush(newMember);
        }

        log.info("[MemberService] GitHub 회원 저장 | registerOrUpdateGithubMember() - END");
        return member.getId();
    }

    /**
     * 인증된 회원 ID로 저장된 GitHub 프로필을 조회한다.
     * @param memberId 인증된 Skillherd 내부 회원 ID
     * @return 로그인한 회원의 프로필
     */
    @Transactional(readOnly = true)
    public MemberProfileResDto getCurrentMember(Long memberId) {
        log.info("[MemberService] 로그인한 회원 정보 조회 | getCurrentMember() - START | memberId: {}", memberId);

        /*
         * 1. 회원 정보 조회
         * 토큰의 내부 회원 ID로 회원을 찾을 수 없으면 404로 처리한다.
         */
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new CustomException(CommonErrorCode.NOT_FOUND));

        /*
         * 2. 응답 변환
         * 저장된 프로필 값을 회원 정보 응답으로 변환한다.
         */
        MemberProfileResDto result = memberMapper.toProfileResDto(member);

        log.info("[MemberService] 로그인한 회원 정보 조회 | getCurrentMember() - END | memberId: {}", memberId);
        return result;
    }
}

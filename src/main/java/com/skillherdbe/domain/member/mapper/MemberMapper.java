package com.skillherdbe.domain.member.mapper;

import com.skillherdbe.domain.member.dto.MemberProfileResDto;
import com.skillherdbe.domain.member.entity.Member;
import org.springframework.stereotype.Component;

@Component
public class MemberMapper {

    /**
     * 저장된 회원 정보를 로그인한 회원의 프로필 응답으로 변환한다.
     * @param member 프로필을 반환할 회원
     * @return 회원 ID와 GitHub 프로필 응답
     */
    public MemberProfileResDto toProfileResDto(Member member) {
        return MemberProfileResDto.builder()
                .memberId(member.getId())
                .githubId(member.getGithubId())
                .githubLogin(member.getGithubLogin())
                .name(member.getName())
                .avatarUrl(member.getAvatarUrl())
                .email(member.getEmail())
                .build();
    }
}

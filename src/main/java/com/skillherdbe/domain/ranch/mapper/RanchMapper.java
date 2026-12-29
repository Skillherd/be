package com.skillherdbe.domain.ranch.mapper;

import com.skillherdbe.domain.ranch.dto.RanchCreateResDto;
import com.skillherdbe.domain.ranch.dto.RanchListItemResDto;
import com.skillherdbe.domain.ranch.entity.MemberRanch;
import com.skillherdbe.domain.ranch.entity.Ranch;
import com.skillherdbe.domain.ranch.repository.RanchListRow;
import org.springframework.stereotype.Component;

@Component
public class RanchMapper {

    /**
     * 저장한 Ranch와 생성자의 멤버십을 생성 응답으로 변환한다.
     * @param ranch 저장된 Ranch
     * @param membership 생성자가 받은 Ranch 멤버십
     * @return Ranch 생성 응답
     */
    public RanchCreateResDto toCreateResDto(Ranch ranch, MemberRanch membership) {
        return RanchCreateResDto.builder()
                .ranchId(ranch.getId())
                .name(ranch.getName())
                .description(ranch.getDescription())
                .githubRepository(new RanchCreateResDto.GithubRepository(
                        ranch.getGithubRepositoryName(), ranch.getGithubRepositoryUrl()))
                .myRole(membership.getRole())
                .updatedAt(ranch.getUpdatedAt())
                .build();
    }

    /**
     * 회원의 Ranch 조회 행을 목록 항목으로 변환한다.
     * @param row Ranch 정보와 요청 회원의 멤버십 역할
     * @return Ranch 목록 항목
     */
    public RanchListItemResDto toListItemResDto(RanchListRow row) {
        return RanchListItemResDto.builder()
                .ranchId(row.ranchId())
                .name(row.name())
                .description(row.description())
                .githubRepository(new RanchListItemResDto.GithubRepository(
                        row.githubRepositoryName(), row.githubRepositoryUrl()))
                .myRole(row.myRole())
                .updatedAt(row.updatedAt())
                .build();
    }
}

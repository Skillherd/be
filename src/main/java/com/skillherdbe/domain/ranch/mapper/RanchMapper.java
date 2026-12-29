package com.skillherdbe.domain.ranch.mapper;

import com.skillherdbe.domain.ranch.dto.RanchCreateResDto;
import com.skillherdbe.domain.ranch.dto.RanchDetailResDto;
import com.skillherdbe.domain.ranch.dto.RanchListItemResDto;
import com.skillherdbe.domain.ranch.dto.RanchMemberRoleResDto;
import com.skillherdbe.domain.ranch.dto.RanchMembersResDto;
import com.skillherdbe.domain.ranch.dto.RanchUpdateResDto;
import com.skillherdbe.domain.ranch.entity.MemberRanch;
import com.skillherdbe.domain.ranch.entity.Ranch;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.domain.ranch.repository.RanchDetailRow;
import com.skillherdbe.domain.ranch.repository.RanchListRow;
import com.skillherdbe.domain.ranch.repository.RanchMemberRow;
import java.util.List;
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

    /**
     * Ranch와 팀원 조회 행을 상세 응답으로 변환한다.
     * @param rows 팀원별 Ranch 상세 조회 행
     * @param connected GitHub App의 저장소 접근 가능 여부
     * @return Ranch 기본 정보와 팀원 목록
     */
    public RanchDetailResDto toDetailResDto(List<RanchDetailRow> rows, boolean connected) {
        RanchDetailRow ranch = rows.getFirst();
        List<RanchDetailResDto.RanchMember> members = rows.stream()
                .map(row -> new RanchDetailResDto.RanchMember(
                        row.memberId(), row.githubLogin(), row.memberName(), row.avatarUrl(), row.role()))
                .toList();

        return RanchDetailResDto.builder()
                .ranchId(ranch.ranchId())
                .name(ranch.ranchName())
                .description(ranch.description())
                .githubRepository(new RanchDetailResDto.GithubRepository(
                        ranch.githubRepositoryName(), ranch.githubRepositoryUrl(), connected))
                .memberCount(members.size())
                .members(members)
                // TODO Skill 개발 시 공통 Skill 목록과 건수를 조회해 매핑한다.
                .sharedSkillCount(null)
                .sharedSkillList(null)
                // TODO Skill Inspection 개발 시 진행 중인 검사와 최근 성공 요약을 매핑한다.
                .processingInspection(null)
                .latestInspectionResult(null)
                .build();
    }

    /**
     * 수정 시각이 반영된 Ranch를 이름 수정 응답으로 변환한다.
     * @param ranch 저장된 Ranch
     * @param role 요청자의 Ranch 권한
     * @return Ranch 수정 응답
     */
    public RanchUpdateResDto toUpdateResDto(Ranch ranch, RanchRole role) {
        return RanchUpdateResDto.builder()
                .ranchId(ranch.getId())
                .name(ranch.getName())
                .description(ranch.getDescription())
                .githubRepository(new RanchUpdateResDto.GithubRepository(
                        ranch.getGithubRepositoryName(), ranch.getGithubRepositoryUrl()))
                .myRole(role)
                .updatedAt(ranch.getUpdatedAt())
                .build();
    }

    /**
     * 팀원 조회 행을 목록 응답으로 변환한다.
     * @param rows Ranch 팀원 조회 행
     * @return 팀원 목록 응답
     */
    public RanchMembersResDto toMembersResDto(List<RanchMemberRow> rows) {
        List<RanchDetailResDto.RanchMember> members = rows.stream()
                .map(row -> new RanchDetailResDto.RanchMember(
                        row.memberId(), row.githubLogin(), row.name(), row.avatarUrl(), row.role()))
                .toList();
        return RanchMembersResDto.builder().members(members).build();
    }

    /**
     * 팀원의 현재 역할을 권한 변경 응답으로 구성한다.
     * @param ranchId 대상 Ranch ID
     * @param memberId 대상 Skillherd 회원 ID
     * @param role 팀원의 현재 역할
     * @return 팀원 권한 응답
     */
    public RanchMemberRoleResDto toMemberRoleResDto(long ranchId, long memberId, RanchRole role) {
        return RanchMemberRoleResDto.builder()
                .ranchId(ranchId)
                .memberId(memberId)
                .role(role)
                .build();
    }
}

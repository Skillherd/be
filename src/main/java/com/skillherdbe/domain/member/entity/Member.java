package com.skillherdbe.domain.member.entity;

import com.skillherdbe.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "members", uniqueConstraints = @UniqueConstraint(name = "uk_members_github_id", columnNames = "github_id"))
public class Member extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "github_id", nullable = false, updatable = false)
    private Long githubId;

    @Column(name = "github_login", nullable = false, length = 255)
    private String githubLogin;

    @Column(columnDefinition = "text")
    private String name;

    @Column(name = "avatar_url", columnDefinition = "text")
    private String avatarUrl;

    @Column(columnDefinition = "text")
    private String email;

    @Builder
    private Member(Long githubId, String githubLogin, String name, String avatarUrl, String email) {
        this.githubId = githubId;
        updateGithubProfile(githubLogin, name, avatarUrl, email);
    }

    public void updateGithubProfile(String githubLogin, String name, String avatarUrl, String email) {
        this.githubLogin = githubLogin;
        this.name = name;
        this.avatarUrl = avatarUrl;
        this.email = email;
    }
}

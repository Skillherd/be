package com.skillherdbe.domain.ranch.entity;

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
@Table(name = "ranches", uniqueConstraints = @UniqueConstraint(
        name = "uk_ranches_id_github_repository_id", columnNames = {"ranch_id", "github_repository_id"}))
public class Ranch extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ranch_id")
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(columnDefinition = "text")
    private String description;

    @Column(name = "github_repository_name", nullable = false, length = 255)
    private String githubRepositoryName;

    @Column(name = "github_repository_id", nullable = false, length = 255)
    private String githubRepositoryId;

    @Column(name = "github_repository_url", nullable = false, columnDefinition = "text")
    private String githubRepositoryUrl;

    @Builder
    private Ranch(String name, String description, String githubRepositoryName, String githubRepositoryId,
            String githubRepositoryUrl) {
        this.name = name;
        this.description = description;
        this.githubRepositoryName = githubRepositoryName;
        this.githubRepositoryId = githubRepositoryId;
        this.githubRepositoryUrl = githubRepositoryUrl;
    }

    public void rename(String name) {
        this.name = name;
    }
}

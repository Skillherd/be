package com.skillherdbe.domain.ranch;

import com.skillherdbe.domain.member.entity.Member;
import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.domain.ranch.entity.Ranch;
import com.skillherdbe.domain.ranch.entity.RanchRole;
import com.skillherdbe.domain.ranch.repository.RanchRepository;
import org.springframework.jdbc.core.JdbcTemplate;

public final class RanchTestFixtures {

    public static final long REPOSITORY_ID = 53108L;
    public static final String REPOSITORY_NAME = "example-team/ranch-project";
    public static final String REPOSITORY_URL = "https://github.com/" + REPOSITORY_NAME;

    private RanchTestFixtures() {
    }

    public static Member saveMember(MemberRepository repository, long githubId, String login) {
        return repository.saveAndFlush(Member.builder().githubId(githubId).githubLogin(login).build());
    }

    public static Ranch saveRanch(RanchRepository repository, String name, String description) {
        return repository.saveAndFlush(Ranch.builder()
                .name(name)
                .description(description)
                .githubRepositoryName(REPOSITORY_NAME)
                .githubRepositoryId(Long.toString(REPOSITORY_ID))
                .githubRepositoryUrl(REPOSITORY_URL)
                .build());
    }

    public static void saveMembership(JdbcTemplate jdbcTemplate, long ranchId, long memberId, RanchRole role) {
        jdbcTemplate.update("INSERT INTO member_ranches (ranch_id, member_id, role) VALUES (?, ?, ?)",
                ranchId, memberId, role.name());
    }
}

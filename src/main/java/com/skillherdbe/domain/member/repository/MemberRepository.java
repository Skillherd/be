package com.skillherdbe.domain.member.repository;

import com.skillherdbe.domain.member.entity.Member;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemberRepository extends JpaRepository<Member, Long> {

    /**
     * GitHub 계정에 연결된 Skillherd 회원을 조회한다.
     * @param githubId GitHub 사용자 숫자 ID
     * @return 이미 연결된 회원 또는 빈 값
     */
    Optional<Member> findByGithubId(Long githubId);

    /**
     * GitHub 계정 ID에 연결된 Skillherd 회원을 한 번에 조회한다.
     * @param githubIds GitHub 계정 ID 목록
     * @return 가입한 Skillherd 회원 목록
     */
    List<Member> findAllByGithubIdIn(Collection<Long> githubIds);
}

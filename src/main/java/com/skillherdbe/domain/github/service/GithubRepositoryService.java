package com.skillherdbe.domain.github.service;

import com.skillherdbe.domain.github.client.GithubAppClient;
import com.skillherdbe.domain.github.client.GithubAppJwtProvider;
import com.skillherdbe.domain.github.dto.GithubRepositoryResDto;
import com.skillherdbe.domain.member.entity.Member;
import com.skillherdbe.domain.member.repository.MemberRepository;
import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import com.skillherdbe.global.response.GlobalSliceResponse;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.SliceImpl;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class GithubRepositoryService {

    private static final Comparator<GithubRepositoryResDto> REPOSITORY_ORDER =
            Comparator.comparing(GithubRepositoryResDto::fullName)
                    .thenComparingLong(GithubRepositoryResDto::repositoryId);

    private final MemberRepository memberRepository;
    private final GithubAppJwtProvider githubAppJwtProvider;
    private final GithubAppClient githubAppClient;

    /**
     * GitHub App과 회원이 함께 접근할 수 있는 저장소를 조회하고 페이지를 반환한다.
     * @param memberId 인증된 Skillherd 회원 ID
     * @param page 1부터 시작하는 페이지 번호
     * @param size 페이지 크기
     * @return 저장소 이름과 ID 순으로 정렬한 목록의 일부
     */
    public GlobalSliceResponse<GithubRepositoryResDto> listAccessibleRepositories(Long memberId, int page, int size) {
        log.info("[GithubRepositoryService] 연결 가능 저장소 조회 | listAccessibleRepositories() - START");

        // 1. GitHub 계정 식별 및 저장소 접근 권한 확인
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new CustomException(CommonErrorCode.NOT_FOUND));
        List<GithubRepositoryResDto> repositories = findAccessibleRepositories(member);

        // 2. 중복 제거와 정렬이 끝난 목록에 요청 페이지 적용
        PageRequest pageable = PageRequest.of(page - 1, size);
        int first = (int) Math.min(pageable.getOffset(), repositories.size());
        int end = (int) Math.min((long) first + size, repositories.size());
        GlobalSliceResponse<GithubRepositoryResDto> result = GlobalSliceResponse.of(
                new SliceImpl<>(repositories.subList(first, end), pageable, end < repositories.size()));

        log.info("[GithubRepositoryService] 연결 가능 저장소 조회 | listAccessibleRepositories() - END | count: {}",
                result.content().size());
        return result;
    }

    /**
     * GitHub App 설치 범위에 지정한 저장소가 있는지 ID로 확인한다.
     * @param githubRepositoryId Ranch에 저장된 GitHub 저장소 ID
     * @return GitHub App이 저장소에 접근할 수 있는지 여부
     */
    public boolean isRepositoryConnected(String githubRepositoryId) {
        log.debug("[GithubRepositoryService] App 저장소 연결 확인 | isRepositoryConnected() - START | repositoryId: {}",
                githubRepositoryId);

        boolean connected = findInstalledRepository(githubRepositoryId).isPresent();

        log.debug("[GithubRepositoryService] App 저장소 연결 확인 | isRepositoryConnected() - END | connected: {}",
                connected);
        return connected;
    }

    /**
     * Ranch에 연결된 앱 설치 범위에서 저장소를 찾고 Contributor의 GitHub 계정 ID를 조회한다.
     * @param githubRepositoryId Ranch에 저장된 GitHub 저장소 ID
     * @return 조회한 Contributor의 GitHub 계정 ID 집합
     */
    public Set<Long> listContributorGithubIds(String githubRepositoryId) {
        log.info("[GithubRepositoryService] 연결 저장소 Contributor 조회 | listContributorGithubIds() - START | repositoryId: {}",
                githubRepositoryId);

        /*
         * 1. 연결된 저장소의 현재 이름과 접근 가능한 설치 토큰으로 Contributor를 조회한다.
         */
        InstalledRepository repository = findInstalledRepository(githubRepositoryId)
                .orElseThrow(() -> new CustomException(CommonErrorCode.CONFLICT));
        Set<Long> githubIds = githubAppClient.listContributors(repository.installationToken(), repository.fullName());

        log.info("[GithubRepositoryService] 연결 저장소 Contributor 조회 | listContributorGithubIds() - END | count: {}",
                githubIds.size());
        return githubIds;
    }

    /**
     * 설치 저장소에서 회원의 GitHub 숫자 ID로 접근이 확인된 저장소를 수집한다.
     * @param member 저장소를 조회하는 Skillherd 회원
     * @return ID별로 중복 제거한 뒤 정렬한 저장소 목록
     */
    public List<GithubRepositoryResDto> findAccessibleRepositories(Member member) {
        log.debug("[GithubRepositoryService] 설치별 저장소 권한 확인 | findAccessibleRepositories() - START");

        // 1. 앱 설치 범위와 설치별 저장소 목록 조회
        String appJwt = githubAppJwtProvider.createToken();
        Map<Long, GithubRepositoryResDto> accessible = new HashMap<>();
        long githubId = member.getGithubId();
        String currentLogin = null;
        for (Long installationId : githubAppClient.listInstallationIds(appJwt)) {
            String installationToken = githubAppClient.createInstallationToken(appJwt, installationId);
            List<GithubRepositoryResDto> repositories = githubAppClient.listRepositories(installationToken);
            if (repositories.isEmpty()) {
                continue;
            }

            // 2. 현재 GitHub 이름을 찾아 이름 변경을 반영하고 권한 응답의 숫자 ID를 대조
            if (currentLogin == null) {
                currentLogin = githubAppClient.findLogin(installationToken, githubId).orElse(null);
            }
            String login = currentLogin != null ? currentLogin : member.getGithubLogin();
            for (GithubRepositoryResDto repository : repositories) {
                if (!accessible.containsKey(repository.repositoryId())
                        && githubAppClient.hasRepositoryAccess(installationToken, repository.fullName(), login, githubId)) {
                    accessible.put(repository.repositoryId(), repository);
                }
            }
        }

        List<GithubRepositoryResDto> result = accessible.values().stream().sorted(REPOSITORY_ORDER).toList();
        log.debug("[GithubRepositoryService] 설치별 저장소 권한 확인 | findAccessibleRepositories() - END | count: {}",
                result.size());
        return result;
    }

    /**
     * 앱이 접근할 수 있는 설치 저장소를 GitHub 숫자 ID로 찾는다.
     * @param githubRepositoryId Ranch에 저장된 GitHub 저장소 ID
     * @return 현재 저장소 이름과 해당 설치 토큰
     */
    private Optional<InstalledRepository> findInstalledRepository(String githubRepositoryId) {
        log.debug("[GithubRepositoryService] 설치 저장소 확인 | findInstalledRepository() - START | repositoryId: {}",
                githubRepositoryId);

        /*
         * 1. 설치별 저장소 목록에서 저장된 ID가 일치하는 첫 저장소를 찾는다.
         */
        String appJwt = githubAppJwtProvider.createToken();
        for (Long installationId : githubAppClient.listInstallationIds(appJwt)) {
            String installationToken = githubAppClient.createInstallationToken(appJwt, installationId);
            Optional<GithubRepositoryResDto> repository = githubAppClient.listRepositories(installationToken).stream()
                    .filter(candidate -> Long.toString(candidate.repositoryId()).equals(githubRepositoryId))
                    .findFirst();
            if (repository.isPresent()) {
                log.debug("[GithubRepositoryService] 설치 저장소 확인 | findInstalledRepository() - END | found: true");
                return Optional.of(new InstalledRepository(repository.get().fullName(), installationToken));
            }
        }
        log.debug("[GithubRepositoryService] 설치 저장소 확인 | findInstalledRepository() - END | found: false");
        return Optional.empty();
    }

    private record InstalledRepository(String fullName, String installationToken) {
    }
}

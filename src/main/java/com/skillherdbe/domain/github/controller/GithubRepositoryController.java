package com.skillherdbe.domain.github.controller;

import com.skillherdbe.domain.github.dto.GithubRepositoryResDto;
import com.skillherdbe.domain.github.service.GithubRepositoryService;
import com.skillherdbe.global.response.GlobalResponse;
import com.skillherdbe.global.response.GlobalSliceResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class GithubRepositoryController implements GithubRepositoryControllerDocs {

    private final GithubRepositoryService repositoryService;

    @Override
    public ResponseEntity<GlobalResponse<GlobalSliceResponse<GithubRepositoryResDto>>> listRepositories(
            Long memberId, int page, int size
    ) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore()) // HTTP 응답에 Cache-COntrol: no-store 헤더를 붙이는 설정. 브라우저, CDN같은 HTTP 캐시에 해당 응답을 저장하지 말라는 지시이다.
                .body(GlobalResponse.success(repositoryService.listAccessibleRepositories(memberId, page, size)));
    }
}

package com.skillherdbe.domain.alarm.service;

import com.skillherdbe.domain.alarm.store.BrowserSseStore;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Slf4j
@Service
@RequiredArgsConstructor
public class AlarmSseService {

    private final BrowserSseStore browserSseStore;

    /**
     * 인증된 회원의 브라우저가 Ranch 초대 알림을 구독한다.
     * @param memberId 인증된 회원 ID
     * @param expiresAt 검증된 Access Token의 만료 시각
     * @return 브라우저에 반환할 SSE 연결
     */
    public SseEmitter subscribe(Long memberId, Instant expiresAt) {
        log.info("[AlarmSseService] 브라우저 알림 구독 | subscribe() - START | memberId: {}", memberId);

        /* 1. Access Token의 만료 시각을 기준으로 브라우저 연결을 등록한다. */
        SseEmitter emitter = browserSseStore.open(memberId, expiresAt);

        log.info("[AlarmSseService] 브라우저 알림 구독 | subscribe() - END | memberId: {}", memberId);
        return emitter;
    }
}

package com.skillherdbe.domain.alarm.store;

import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Slf4j
@Component
public class BrowserSseStore {

    private final ConcurrentHashMap<Long, List<SseEmitter>> emittersByMember = new ConcurrentHashMap<>();
    private final Clock clock;
    private final Executor sendExecutor;

    public BrowserSseStore(Clock clock, @Qualifier("browserSseSendExecutor") Executor sendExecutor) {
        this.clock = clock;
        this.sendExecutor = sendExecutor;
    }

    /**
     * 요청에 사용한 Access Token의 남은 유효 시간만큼 유지되는 브라우저 연결을 연다.
     * @param memberId 인증된 회원 ID
     * @param expiresAt 검증된 Access Token의 만료 시각
     * @return 회원에게 등록한 SSE 연결
     */
    public SseEmitter open(Long memberId, Instant expiresAt) {
        long timeoutMillis = Duration.between(clock.instant(), expiresAt).toMillis();
        if (timeoutMillis <= 0) {
            throw new CustomException(CommonErrorCode.EXPIRED_TOKEN);
        }

        SseEmitter emitter = new SseEmitter(timeoutMillis);
        register(memberId, emitter);
        return emitter;
    }

    void register(Long memberId, SseEmitter emitter) {
        emitter.onTimeout(() -> close(memberId, emitter));
        emitter.onCompletion(() -> remove(memberId, emitter));
        emitter.onError(error -> remove(memberId, emitter));

        try {
            emitter.send(SseEmitter.event().comment(" connected"));
        } catch (IOException | IllegalStateException exception) {
            log.warn("SSE 연결 초기화 실패 | memberId: {}", memberId, exception);
            throw new CustomException(CommonErrorCode.INTERNAL_SERVER_ERROR);
        }

        emittersByMember.compute(memberId, (id, current) -> {
            List<SseEmitter> emitters = current == null ? new CopyOnWriteArrayList<>() : current;
            emitters.add(emitter);
            return emitters;
        });
    }

    /**
     * 회원의 모든 브라우저 연결에 SSE 프레임을 전송한다.
     * @param memberId 수신 회원 ID
     * @param eventFactory 연결별로 새 프레임을 생성하는 함수
     */
    public void sendToMember(Long memberId, Supplier<SseEmitter.SseEventBuilder> eventFactory) {
        List<SseEmitter> emitters = emittersByMember.getOrDefault(memberId, List.of());
        for (SseEmitter emitter : emitters) {
            try {
                sendExecutor.execute(() -> sendIfRegistered(memberId, emitter, eventFactory));
            } catch (RejectedExecutionException exception) {
                close(memberId, emitter);
                log.debug("SSE 전송 작업을 등록하지 못했습니다. | memberId: {}", memberId, exception);
            }
        }
    }

    /** 활성 연결에 주석 프레임을 보내고 끊어진 연결을 감지한다. */
    public void sendHeartbeats() {
        emittersByMember.keySet().forEach(memberId ->
                sendToMember(memberId, () -> SseEmitter.event().comment(" keep-alive")));
    }

    private void sendIfRegistered(Long memberId, SseEmitter emitter,
            Supplier<SseEmitter.SseEventBuilder> eventFactory) {
        if (!emittersByMember.getOrDefault(memberId, List.of()).contains(emitter)) {
            return;
        }

        try {
            emitter.send(eventFactory.get());
        } catch (IOException exception) {
            // 소켓 오류 후 HTTP 요청 종료는 서블릿 컨테이너가 처리한다.
            remove(memberId, emitter);
            log.debug("SSE 연결이 끊겼습니다. | memberId: {}", memberId, exception);
        } catch (IllegalStateException exception) {
            if (remove(memberId, emitter)) {
                emitter.completeWithError(exception);
            }
            log.debug("SSE 전송에 실패했습니다. | memberId: {}", memberId, exception);
        }
    }

    private void close(Long memberId, SseEmitter emitter) {
        if (remove(memberId, emitter)) {
            emitter.complete();
        }
    }

    private boolean remove(Long memberId, SseEmitter emitter) {
        AtomicBoolean removed = new AtomicBoolean();
        emittersByMember.computeIfPresent(memberId, (id, emitters) -> {
            removed.set(emitters.removeIf(registered -> registered == emitter));
            return emitters.isEmpty() ? null : emitters;
        });
        return removed.get();
    }
}

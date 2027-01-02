package com.skillherdbe.domain.alarm.store;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.skillherdbe.global.exception.CommonErrorCode;
import com.skillherdbe.global.exception.CustomException;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class BrowserSseStoreTest {

    private static final Long MEMBER_ID = 7L;
    private static final Instant NOW = Instant.parse("2027-01-02T03:00:00Z");

    private final BrowserSseStore store = new BrowserSseStore(Clock.fixed(NOW, ZoneOffset.UTC), Runnable::run);

    @Test
    @DisplayName("같은 회원의 각 연결은 해당 토큰의 남은 유효 시간을 사용한다")
    void 연결별_Access_Token_유효_시간_적용_성공() {
        // given / when
        SseEmitter first = store.open(MEMBER_ID, NOW.plusSeconds(7));
        SseEmitter second = store.open(MEMBER_ID, NOW.plusSeconds(24));

        // then
        assertThat(first.getTimeout()).isEqualTo(7_000L);
        assertThat(second.getTimeout()).isEqualTo(24_000L);
        assertThat(connections().get(MEMBER_ID)).isEqualTo(List.of(first, second));
    }

    @Test
    @DisplayName("토큰 만료 시각에 새 연결을 열 수 없다")
    void 연결_등록_실패_토큰_만료() {
        // given / when / then
        assertThatThrownBy(() -> store.open(MEMBER_ID, NOW))
                .isInstanceOfSatisfying(CustomException.class, exception ->
                        assertThat(exception.getErrorCode()).isEqualTo(CommonErrorCode.EXPIRED_TOKEN));
        assertThat(connections()).isEmpty();
    }

    @Test
    @DisplayName("이벤트를 해당 회원의 모든 연결에 전달한다")
    void 회원별_복수_연결_전송_성공() throws IOException {
        // given
        SseEmitter first = register(MEMBER_ID);
        SseEmitter second = register(MEMBER_ID);
        SseEmitter anotherMember = register(8L);
        clearInvocations(first, second, anotherMember);

        // when
        store.sendToMember(MEMBER_ID, () -> SseEmitter.event().name("ranch-invitations.changed")
                .data(Map.of("scope", "received")));

        // then
        verify(first).send(any(SseEmitter.SseEventBuilder.class));
        verify(second).send(any(SseEmitter.SseEventBuilder.class));
        verifyNoInteractions(anotherMember);
    }

    @Test
    @DisplayName("만료된 연결만 완료하고 마지막 연결이 닫힐 때 회원 항목을 제거한다")
    void 만료된_연결과_빈_회원_항목_정리_성공() throws IOException {
        // given
        SseEmitter first = register(MEMBER_ID);
        SseEmitter second = register(MEMBER_ID);
        ArgumentCaptor<Runnable> timeout = ArgumentCaptor.forClass(Runnable.class);
        ArgumentCaptor<Runnable> completion = ArgumentCaptor.forClass(Runnable.class);
        verify(first).onTimeout(timeout.capture());
        verify(first).onCompletion(completion.capture());
        verify(second).onCompletion(completion.capture());
        clearInvocations(first, second);

        // when
        timeout.getValue().run();
        completion.getAllValues().getFirst().run();
        store.sendHeartbeats();

        // then
        verify(first).complete();
        verify(first, never()).send(any(SseEmitter.SseEventBuilder.class));
        verify(second).send(any(SseEmitter.SseEventBuilder.class));
        assertThat(connections().get(MEMBER_ID)).isEqualTo(List.of(second));

        completion.getAllValues().getLast().run();
        assertThat(connections()).isEmpty();
    }

    @Test
    @DisplayName("한 연결의 쓰기 실패가 같은 회원의 다른 연결을 끊지 않는다")
    void 전송_실패한_연결만_정리_성공() throws IOException {
        // given
        SseEmitter disconnected = register(MEMBER_ID);
        SseEmitter active = register(MEMBER_ID);
        clearInvocations(disconnected, active);
        doThrow(new IOException("disconnected"))
                .when(disconnected).send(any(SseEmitter.SseEventBuilder.class));

        // when
        store.sendHeartbeats();

        // then
        verify(active).send(any(SseEmitter.SseEventBuilder.class));
        verify(disconnected, never()).complete();
        assertThat(connections().get(MEMBER_ID)).isEqualTo(List.of(active));
    }

    @Test
    @DisplayName("마지막 연결 종료와 새 연결 등록이 겹쳐도 새 연결은 남는다")
    void 연결_등록과_정리_경합_성공() throws Exception {
        // given
        SseEmitter previous = register(MEMBER_ID);
        SseEmitter next = mock(SseEmitter.class);
        ArgumentCaptor<Runnable> completion = ArgumentCaptor.forClass(Runnable.class);
        verify(previous).onCompletion(completion.capture());
        CyclicBarrier barrier = new CyclicBarrier(2);

        // when
        try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<?> closing = threads.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                completion.getValue().run();
                return null;
            });
            Future<?> opening = threads.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                store.register(MEMBER_ID, next);
                return null;
            });
            closing.get(5, TimeUnit.SECONDS);
            opening.get(5, TimeUnit.SECONDS);
        }

        // then
        assertThat(connections().get(MEMBER_ID)).isEqualTo(List.of(next));
    }

    private SseEmitter register(Long memberId) {
        SseEmitter emitter = mock(SseEmitter.class);
        store.register(memberId, emitter);
        return emitter;
    }

    private Map<?, ?> connections() {
        return (Map<?, ?>) ReflectionTestUtils.getField(store, "emittersByMember");
    }
}

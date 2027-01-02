package com.skillherdbe.domain.alarm.config;

import com.skillherdbe.domain.alarm.store.BrowserSseStore;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration(proxyBeanMethods = false)
public class AlarmSseConfig {

    private static final long HEARTBEAT_INTERVAL_SECONDS = 20;

    @Bean(defaultCandidate = false)
    public ThreadPoolTaskExecutor browserSseSendExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("browser-sse-send-");
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(8);
        executor.setQueueCapacity(256);
        return executor;
    }

    @Bean(defaultCandidate = false, destroyMethod = "shutdownNow")
    public ScheduledExecutorService browserSseHeartbeatExecutor(BrowserSseStore browserSseStore) {
        ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(
                Thread.ofPlatform().daemon().name("browser-sse-heartbeat").factory());
        executor.scheduleWithFixedDelay(browserSseStore::sendHeartbeats,
                HEARTBEAT_INTERVAL_SECONDS, HEARTBEAT_INTERVAL_SECONDS, TimeUnit.SECONDS);
        return executor;
    }
}

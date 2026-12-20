package com.shiv.chat_bakend.configuration;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.RejectedExecutionException;

/**
 * Configures Spring {@code @Async} execution support.
 * Note: {@code notificationExecutor} is currently not wired to any {@code @Async} call sites;
 * real-time notification dispatch runs through {@code ConversationSerialExecutor}.
 */
@Configuration
@EnableAsync
@Slf4j
public class AsyncConfig {

    @Bean(name = "notificationExecutor")
    public ThreadPoolTaskExecutor notificationExecutor(
            @Value("${chat.async.notification.core-pool-size:5}") int corePoolSize,
            @Value("${chat.async.notification.max-pool-size:10}") int maxPoolSize,
            @Value("${chat.async.notification.queue-capacity:500}") int queueCapacity
    ) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(corePoolSize);
        executor.setMaxPoolSize(maxPoolSize);
        executor.setQueueCapacity(queueCapacity);
        executor.setThreadNamePrefix("NotifExec-");
        executor.setRejectedExecutionHandler((r, e) -> {
            log.error("CRITICAL: Notification task rejected by notificationExecutor! Active threads: {}, Queue size: {}",
                    e.getActiveCount(), e.getQueue().size());
            throw new RejectedExecutionException("notificationExecutor saturated; task rejected");
        });
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }
}

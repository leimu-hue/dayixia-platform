package com.dayixia.server.job;

import com.dayixia.fileresource.api.ResourceCleanupRunner;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class FileResourceCleanupJob {

    private static final long CLEANUP_PERIOD_MINUTES = 5;

    private final ResourceCleanupRunner cleanupRunner;

    @EventListener(ApplicationReadyEvent.class)
    public void cleanOnStartup() {
        run("startup");
    }

    @Scheduled(fixedDelay = CLEANUP_PERIOD_MINUTES, timeUnit = TimeUnit.MINUTES, initialDelay = CLEANUP_PERIOD_MINUTES)
    public void scheduledClean() {
        run("scheduled");
    }

    private void run(String trigger) {
        try {
            int cleaned = cleanupRunner.cleanOneRound();
            log.info("File resource cleanup round finished trigger={} cleaned={}", trigger, cleaned);
        } catch (RuntimeException e) {
            log.error("File resource cleanup failed trigger={}", trigger, e);
        }
    }
}

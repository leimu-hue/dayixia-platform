package com.dayixia.server.job;

import com.dayixia.ai.workspace.api.ProjectService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 启动后首轮与每 5 分钟批量清理到期项目目录。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProjectDataPurgeJob {

    private static final int BATCH_SIZE = 20;

    private final ProjectService projectService;

    /**
     * 启动后执行首轮到期项目目录清理。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void purgeOnStartup() {
        run("startup");
    }

    /**
     * 定时执行到期项目目录清理。
     */
    @Scheduled(fixedDelay = 300_000, initialDelay = 300_000)
    public void scheduledPurge() {
        run("scheduled");
    }

    private void run(String trigger) {
        try {
            int processed = projectService.purgeDueProjects(BATCH_SIZE);
            log.info("Project data purge round finished trigger={} processed={}", trigger, processed);
        } catch (RuntimeException e) {
            log.error("Project data purge failed trigger={}", trigger, e);
        }
    }
}

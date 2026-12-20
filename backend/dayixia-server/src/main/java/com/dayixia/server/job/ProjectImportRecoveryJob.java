package com.dayixia.server.job;

import com.dayixia.ai.workspace.api.ProjectService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 启动后首轮与每分钟恢复超时未完成的项目导入任务。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProjectImportRecoveryJob {

    private final ProjectService projectService;

    /**
     * 启动后执行首轮超时项目导入恢复。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void recoverOnStartup() {
        run("startup");
    }

    /**
     * 定时恢复超时未完成的项目导入任务。
     */
    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void scheduledRecover() {
        run("scheduled");
    }

    private void run(String trigger) {
        try {
            projectService.recoverInterruptedImports();
            log.info("Project import recovery round finished trigger={}", trigger);
        } catch (RuntimeException e) {
            log.error("Project import recovery failed trigger={}", trigger, e);
        }
    }
}

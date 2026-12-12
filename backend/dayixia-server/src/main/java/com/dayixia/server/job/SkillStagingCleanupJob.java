package com.dayixia.server.job;

import com.dayixia.ai.skill.staging.service.SkillStagingCleaner;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 技能暂存回收的触发入口：只决定「何时跑」，回收逻辑留在业务模块。
 *
 * <p>启动补扫与周期巡检调用同一个方法：两者执行的是同一轮幂等回收，重复执行不会多删，
 * 因此不需要区分入口，也不需要互斥。
 *
 * <p>异常在这里截断，不外抛：启动补扫抛异常会让应用启动失败，周期巡检抛异常只会丢掉这一轮，
 * 两种后果都比「清理失败」严重；记录后由下一轮自愈，业务侧每批已各自兜底。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SkillStagingCleanupJob {

    /**
     * 巡检周期：暂存结果以小时级有效，分钟级巡检足够。
     */
    private static final long CLEANUP_PERIOD_MINUTES = 5;

    private final SkillStagingCleaner cleaner;

    /**
     * 启动后补一次扫描：清理任务停机期间积累的过期批次。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void cleanOnStartup() {
        run("startup");
    }

    /**
     * 周期性扫描。
     */
    @Scheduled(fixedDelay = CLEANUP_PERIOD_MINUTES, timeUnit = TimeUnit.MINUTES)
    public void scheduledClean() {
        run("scheduled");
    }

    private void run(String trigger) {
        try {
            cleaner.cleanExpired();
        } catch (RuntimeException e) {
            log.error("Skill staging cleanup failed trigger={}", trigger, e);
        }
    }
}

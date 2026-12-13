package com.dayixia.ai.skill.support;

import com.dayixia.ai.skill.storage.ResourceSkillStorage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 技能资源清理登记：资源 ID 变更与待清理状态进入同一事务。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SkillStorageCleaner {

    private final ResourceSkillStorage storage;

    /**
     * 在当前业务事务中登记资源清理。
     */
    public void requestDelete(Long resourceId) {
        if (resourceId == null || resourceId <= 0) {
            return;
        }
        storage.delete(resourceId);
    }

    /**
     * 新资源写入后业务事务回滚时，在事务结束后登记补偿清理。
     */
    public void deleteAfterRollback(Long resourceId) {
        if (resourceId == null || resourceId <= 0) {
            return;
        }
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            try {
                storage.delete(resourceId);
            } catch (RuntimeException e) {
                log.warn("Failed to register cleanup for rolled back skill resource resourceId={}", resourceId, e);
            }
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_ROLLED_BACK) {
                    return;
                }
                try {
                    storage.delete(resourceId);
                } catch (RuntimeException e) {
                    log.warn("Failed to register cleanup for rolled back skill resource resourceId={}", resourceId, e);
                }
            }
        });
    }
}

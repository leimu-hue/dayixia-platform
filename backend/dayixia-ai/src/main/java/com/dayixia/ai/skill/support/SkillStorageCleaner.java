package com.dayixia.ai.skill.support;

import com.dayixia.ai.skill.storage.SkillStorage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 技能文件目录清理：事务提交后再删目录。
 *
 * <p>提交前删除会让正在读取旧索引的请求拿到缺失文件；删除失败只记日志，
 * 孤儿目录由运维按「数据库未引用的目录」手工清理，本期不做定时任务。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SkillStorageCleaner {

    private final SkillStorage storage;

    /**
     * 事务提交后删除目录；无事务时立即删除。
     *
     * @param storageKey 技能版本目录键，可为空
     */
    public void deleteAfterCommit(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deleteNow(storageKey);
                }
            });
        } else {
            deleteNow(storageKey);
        }
    }

    private void deleteNow(String storageKey) {
        try {
            storage.delete(storageKey);
        } catch (RuntimeException e) {
            log.warn("Failed to delete skill storage dir storageKey={}", storageKey, e);
        }
    }
}

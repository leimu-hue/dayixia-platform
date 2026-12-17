package com.dayixia.ai.skill.support;

import com.dayixia.cache.CacheNames;
import com.dayixia.cache.lock.CacheLock;
import com.dayixia.cache.lock.LockHandle;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * 串行执行单个技能的变更，并确保互斥锁的生命周期覆盖数据库事务。
 */
@Component
@RequiredArgsConstructor
public class SkillLockTemplate {

    private static final Duration WAIT_TIMEOUT = Duration.ofSeconds(5);

    private final CacheLock cacheLock;
    private final PlatformTransactionManager transactionManager;

    public <T> T executeInNewTransaction(Long skillId, Supplier<T> action) {
        try (LockHandle ignored = acquire(skillId)) {
            TransactionTemplate transaction = new TransactionTemplate(transactionManager);
            transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            return transaction.execute(status -> action.get());
        }
    }

    public void executeInNewTransaction(Long skillId, Runnable action) {
        executeInNewTransaction(skillId, () -> {
            action.run();
            return null;
        });
    }

    public <T> T executeInCurrentTransaction(Long skillId, Supplier<T> action) {
        LockHandle handle = acquire(skillId);
        if (!TransactionSynchronizationManager.isSynchronizationActive()
                || !TransactionSynchronizationManager.isActualTransactionActive()) {
            try (handle) {
                return action.get();
            }
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                handle.close();
            }
        });
        return action.get();
    }

    private LockHandle acquire(Long skillId) {
        try {
            LockHandle handle = cacheLock.acquire(CacheNames.skillLock(skillId), WAIT_TIMEOUT);
            if (handle == null) {
                throw new BusinessException(ErrorCode.DATA_CONFLICT);
            }
            return handle;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.DATA_CONFLICT, e);
        }
    }
}

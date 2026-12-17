package com.dayixia.cache.lock;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.common.tx.TransactionHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * 在缓存锁保护下执行事务操作，确保锁的生命周期覆盖数据库事务。
 */
@Component
@RequiredArgsConstructor
public class LockedTransactionTemplate {

    private final CacheLock cacheLock;
    private final TransactionHelper transactionHelper;

    public <T> T executeInNewTransaction(String lockKey, Duration waitTimeout, Supplier<T> action) {
        try (LockHandle ignored = acquire(lockKey, waitTimeout)) {
            return transactionHelper.executeInNewTransaction(action);
        }
    }

    public void executeInNewTransactionWithoutResult(String lockKey, Duration waitTimeout, Runnable action) {
        try (LockHandle ignored = acquire(lockKey, waitTimeout)) {
            transactionHelper.executeInNewTransactionWithoutResult(action);
        }
    }

    public <T> T executeInCurrentTransaction(String lockKey, Duration waitTimeout, Supplier<T> action) {
        LockHandle handle = acquire(lockKey, waitTimeout);
        if (!hasActiveTransaction()) {
            try (handle) {
                return action.get();
            }
        }
        transactionHelper.executeAfterCompletion(handle::close);
        return action.get();
    }

    public void executeInCurrentTransactionWithoutResult(String lockKey, Duration waitTimeout, Runnable action) {
        LockHandle handle = acquire(lockKey, waitTimeout);
        if (!hasActiveTransaction()) {
            try (handle) {
                action.run();
            }
            return;
        }
        transactionHelper.executeAfterCompletion(handle::close);
        action.run();
    }

    private boolean hasActiveTransaction() {
        return TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive();
    }

    private LockHandle acquire(String lockKey, Duration waitTimeout) {
        try {
            LockHandle handle = cacheLock.acquire(lockKey, waitTimeout);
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

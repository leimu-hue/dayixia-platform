package com.dayixia.common.tx;

import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * 统一封装手写事务边界与事务完成回调。
 */
@Component
public class TransactionHelper {

    private final TransactionTemplate requiredTransaction;
    private final TransactionTemplate requiresNewTransaction;

    public TransactionHelper(PlatformTransactionManager transactionManager) {
        this.requiredTransaction = new TransactionTemplate(transactionManager);
        this.requiresNewTransaction = new TransactionTemplate(transactionManager);
        this.requiresNewTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public <T> T executeInTransaction(Supplier<T> action) {
        return requiredTransaction.execute(status -> action.get());
    }

    public void executeInTransactionWithoutResult(Runnable action) {
        requiredTransaction.executeWithoutResult(status -> action.run());
    }

    public <T> T executeInNewTransaction(Supplier<T> action) {
        return requiresNewTransaction.execute(status -> action.get());
    }

    public void executeInNewTransactionWithoutResult(Runnable action) {
        requiresNewTransaction.executeWithoutResult(status -> action.run());
    }

    /**
     * 有实际事务时在提交后执行；无事务时立即执行。
     */
    public void executeAfterCommit(Runnable action) {
        if (!hasActiveTransaction()) {
            action.run();
            return;
        }
        registerAfterCompletion(status -> {
            if (status == TransactionSynchronization.STATUS_COMMITTED) {
                action.run();
            }
        });
    }

    /**
     * 有实际事务时在回滚后执行；无事务时立即执行，供事务已结束后补偿调用。
     */
    public void executeAfterRollback(Runnable action) {
        if (!hasActiveTransaction()) {
            action.run();
            return;
        }
        registerAfterCompletion(status -> {
            if (status == TransactionSynchronization.STATUS_ROLLED_BACK) {
                action.run();
            }
        });
    }

    /**
     * 有实际事务时在事务完成后执行；无事务时立即执行。
     */
    public void executeAfterCompletion(Runnable action) {
        if (!hasActiveTransaction()) {
            action.run();
            return;
        }
        registerAfterCompletion(status -> action.run());
    }

    private boolean hasActiveTransaction() {
        return TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive();
    }

    private void registerAfterCompletion(IntConsumer action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                action.accept(status);
            }
        });
    }
}

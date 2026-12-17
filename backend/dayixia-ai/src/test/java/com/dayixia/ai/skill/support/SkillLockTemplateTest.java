package com.dayixia.ai.skill.support;

import com.dayixia.cache.CacheNames;
import com.dayixia.cache.lock.CacheLock;
import com.dayixia.cache.lock.LockHandle;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
/**
 * 验证技能锁与数据库事务的执行顺序和释放时机。
 */
class SkillLockTemplateTest {

    @Mock private CacheLock cacheLock;
    @Mock private PlatformTransactionManager transactionManager;
    @Mock private LockHandle handle;
    @Mock private TransactionStatus transactionStatus;

    private SkillLockTemplate template;

    @Test
    void skillLockKeyIncludesSkillId() {
        assertThat(CacheNames.skillLock(9L)).isEqualTo("lock:skill:9");
    }

    @BeforeEach
    void setUp() throws InterruptedException {
        template = new SkillLockTemplate(cacheLock, transactionManager);
    }

    @Test
    void executeInNewTransaction_acquiresBeforeTransactionAndReleasesAfterCommit() throws InterruptedException {
        when(cacheLock.acquire(CacheNames.skillLock(9L), Duration.ofSeconds(5))).thenReturn(handle);
        when(transactionManager.getTransaction(any())).thenReturn(transactionStatus);

        String result = template.executeInNewTransaction(9L, () -> "done");

        assertThat(result).isEqualTo("done");
        InOrder order = inOrder(cacheLock, transactionManager, handle);
        order.verify(cacheLock).acquire(CacheNames.skillLock(9L), Duration.ofSeconds(5));
        order.verify(transactionManager).getTransaction(any());
        order.verify(transactionManager).commit(transactionStatus);
        order.verify(handle).close();
    }

    @Test
    void executeInNewTransaction_timeoutReturnsDataConflictWithoutTransaction() throws InterruptedException {
        when(cacheLock.acquire(eq(CacheNames.skillLock(9L)), any())).thenReturn(null);

        assertThatThrownBy(() -> template.executeInNewTransaction(9L, () -> "unreachable"))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.DATA_CONFLICT));

        verifyNoInteractions(transactionManager);
    }

    @Test
    void executeInCurrentTransaction_releasesAfterTransactionCompletion() throws InterruptedException {
        when(cacheLock.acquire(CacheNames.skillLock(9L), Duration.ofSeconds(5))).thenReturn(handle);
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
        try {
            assertThat(template.executeInCurrentTransaction(9L, () -> "frozen")).isEqualTo("frozen");
            verify(handle, never()).close();

            TransactionSynchronization synchronization =
                    TransactionSynchronizationManager.getSynchronizations().getFirst();
            synchronization.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);

            verify(handle).close();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }
}

package com.dayixia.cache.lock;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.common.tx.TransactionHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
/**
 * 验证缓存锁与数据库事务的执行顺序和释放时机。
 */
class LockedTransactionTemplateTest {

    @Mock
    private CacheLock cacheLock;
    @Mock
    private PlatformTransactionManager transactionManager;
    @Mock
    private LockHandle handle;
    @Mock
    private TransactionStatus transactionStatus;

    private LockedTransactionTemplate template;

    @BeforeEach
    void setUp() {
        template = new LockedTransactionTemplate(cacheLock, new TransactionHelper(transactionManager));
    }

    @Test
    void executeInNewTransaction_acquiresBeforeTransactionAndReleasesAfterCommit() throws InterruptedException {
        when(cacheLock.acquire("lock:item:9", Duration.ofSeconds(5))).thenReturn(handle);
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);

        String result = template.executeInNewTransaction("lock:item:9", Duration.ofSeconds(5), () -> "done");

        assertThat(result).isEqualTo("done");
        InOrder order = inOrder(cacheLock, transactionManager, handle);
        order.verify(cacheLock).acquire("lock:item:9", Duration.ofSeconds(5));
        order.verify(transactionManager).getTransaction(any());
        order.verify(transactionManager).commit(transactionStatus);
        order.verify(handle).close();
    }

    @Test
    void executeInNewTransactionWithoutResult_runsActionInsideTransaction() throws InterruptedException {
        when(cacheLock.acquire("lock:item:9", Duration.ofSeconds(5))).thenReturn(handle);
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);
        AtomicBoolean executed = new AtomicBoolean();

        template.executeInNewTransactionWithoutResult("lock:item:9", Duration.ofSeconds(5),
                () -> executed.set(true));

        assertThat(executed).isTrue();
        verify(transactionManager).commit(transactionStatus);
        verify(handle).close();
    }

    @Test
    void executeInNewTransaction_timeoutReturnsDataConflictWithoutTransaction() throws InterruptedException {
        when(cacheLock.acquire(eq("lock:item:9"), any())).thenReturn(null);

        assertThatThrownBy(() -> template.executeInNewTransaction("lock:item:9", Duration.ofSeconds(5),
                () -> "unreachable"))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.DATA_CONFLICT));

        verifyNoInteractions(transactionManager);
    }

    @Test
    void executeInCurrentTransaction_releasesAfterTransactionCompletion() throws InterruptedException {
        when(cacheLock.acquire("lock:item:9", Duration.ofSeconds(5))).thenReturn(handle);
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
        try {
            assertThat(template.executeInCurrentTransaction("lock:item:9", Duration.ofSeconds(5), () -> "frozen"))
                    .isEqualTo("frozen");
            verify(handle, never()).close();

            TransactionSynchronization synchronization =
                    TransactionSynchronizationManager.getSynchronizations().getFirst();
            synchronization.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);

            verify(handle).close();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }

    @Test
    void executeInCurrentTransaction_withoutActiveTransactionRunsAndReleasesImmediately()
            throws InterruptedException {
        when(cacheLock.acquire("lock:item:9", Duration.ofSeconds(5))).thenReturn(handle);

        assertThat(template.executeInCurrentTransaction("lock:item:9", Duration.ofSeconds(5), () -> "value"))
                .isEqualTo("value");

        verify(handle).close();
        verifyNoInteractions(transactionManager);
    }
}

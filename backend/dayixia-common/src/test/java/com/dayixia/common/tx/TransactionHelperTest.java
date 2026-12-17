package com.dayixia.common.tx;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransactionHelperTest {

    @Mock
    private PlatformTransactionManager transactionManager;
    @Mock
    private TransactionStatus transactionStatus;

    private TransactionHelper helper;

    @BeforeEach
    void setUp() {
        helper = new TransactionHelper(transactionManager);
    }

    @Test
    void executeInTransaction_usesRequiredPropagationAndCommits() {
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);
        ArgumentCaptor<TransactionDefinition> definition = ArgumentCaptor.forClass(TransactionDefinition.class);

        String result = helper.executeInTransaction(() -> "done");

        assertThat(result).isEqualTo("done");
        verify(transactionManager).getTransaction(definition.capture());
        assertThat(definition.getValue().getPropagationBehavior())
                .isEqualTo(TransactionDefinition.PROPAGATION_REQUIRED);
        verify(transactionManager).commit(transactionStatus);
    }

    @Test
    void executeInNewTransaction_usesRequiresNewPropagation() {
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);
        ArgumentCaptor<TransactionDefinition> definition = ArgumentCaptor.forClass(TransactionDefinition.class);

        helper.executeInNewTransaction(() -> "done");

        verify(transactionManager).getTransaction(definition.capture());
        assertThat(definition.getValue().getPropagationBehavior())
                .isEqualTo(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        verify(transactionManager).commit(transactionStatus);
    }

    @Test
    void executeInTransactionWithoutResult_runsActionAndCommits() {
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);
        AtomicBoolean executed = new AtomicBoolean();

        helper.executeInTransactionWithoutResult(() -> executed.set(true));

        assertThat(executed).isTrue();
        verify(transactionManager).commit(transactionStatus);
    }

    @Test
    void executeInNewTransactionWithoutResult_rollsBackOnException() {
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);

        assertThatThrownBy(() -> helper.executeInNewTransactionWithoutResult(() -> {
            throw new IllegalStateException("boom");
        })).isInstanceOf(IllegalStateException.class);

        verify(transactionManager).rollback(transactionStatus);
        verify(transactionManager, never()).commit(transactionStatus);
    }

    @Test
    void executeAfterCommit_runsOnlyOnCommit() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
        try {
            AtomicBoolean executed = new AtomicBoolean();
            helper.executeAfterCommit(() -> executed.set(true));
            TransactionSynchronization synchronization =
                    TransactionSynchronizationManager.getSynchronizations().getFirst();

            synchronization.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
            assertThat(executed).isFalse();

            synchronization.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
            assertThat(executed).isTrue();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }

    @Test
    void executeAfterRollback_runsOnlyOnRollback() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
        try {
            AtomicBoolean executed = new AtomicBoolean();
            helper.executeAfterRollback(() -> executed.set(true));
            TransactionSynchronization synchronization =
                    TransactionSynchronizationManager.getSynchronizations().getFirst();

            synchronization.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
            assertThat(executed).isFalse();

            synchronization.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
            assertThat(executed).isTrue();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }

    @Test
    void executeAfterCompletion_runsForUnknownStatus() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
        try {
            AtomicBoolean executed = new AtomicBoolean();
            helper.executeAfterCompletion(() -> executed.set(true));
            TransactionSynchronization synchronization =
                    TransactionSynchronizationManager.getSynchronizations().getFirst();

            synchronization.afterCompletion(TransactionSynchronization.STATUS_UNKNOWN);

            assertThat(executed).isTrue();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }

    @Test
    void afterMethods_withoutActiveTransaction_runImmediately() {
        AtomicInteger count = new AtomicInteger();

        helper.executeAfterCommit(count::incrementAndGet);
        helper.executeAfterRollback(count::incrementAndGet);
        helper.executeAfterCompletion(count::incrementAndGet);

        assertThat(count).hasValue(3);
    }
}

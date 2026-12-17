package com.dayixia.ai.skill.support;

import com.dayixia.ai.skill.storage.ResourceSkillStorage;
import com.dayixia.common.tx.TransactionHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SkillStorageCleanerTest {

    @Mock
    private ResourceSkillStorage storage;
    @Mock
    private TransactionHelper transactionHelper;

    private SkillStorageCleaner cleaner;

    @BeforeEach
    void setUp() {
        cleaner = new SkillStorageCleaner(storage, transactionHelper);
    }

    @Test
    void deleteAfterRollback_nonPositiveId_skipsRegistration() {
        cleaner.deleteAfterRollback(null);
        cleaner.deleteAfterRollback(0L);

        verifyNoInteractions(storage, transactionHelper);
    }

    @Test
    void deleteAfterRollback_validId_registersRollbackCleanup() {
        doAnswer(invocation -> {
            ((Runnable) invocation.getArgument(0)).run();
            return null;
        }).when(transactionHelper).executeAfterRollback(any(Runnable.class));

        cleaner.deleteAfterRollback(11L);

        verify(transactionHelper).executeAfterRollback(any(Runnable.class));
        verify(storage).delete(11L);
    }

    @Test
    void deleteAfterRollback_cleanupFailure_doesNotPropagate() {
        doAnswer(invocation -> {
            ((Runnable) invocation.getArgument(0)).run();
            return null;
        }).when(transactionHelper).executeAfterRollback(any(Runnable.class));
        doThrow(new IllegalStateException("storage failure")).when(storage).delete(11L);

        assertThatCode(() -> cleaner.deleteAfterRollback(11L)).doesNotThrowAnyException();
    }
}

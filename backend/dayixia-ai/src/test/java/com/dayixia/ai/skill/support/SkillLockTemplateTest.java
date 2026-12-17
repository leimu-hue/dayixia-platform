package com.dayixia.ai.skill.support;

import com.dayixia.cache.CacheNames;
import com.dayixia.cache.lock.LockedTransactionTemplate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * 验证技能锁模板到通用带锁事务模板的适配。
 */
@ExtendWith(MockitoExtension.class)
class SkillLockTemplateTest {

    @Mock
    private LockedTransactionTemplate lockedTransactionTemplate;

    private SkillLockTemplate template;

    @BeforeEach
    void setUp() {
        template = new SkillLockTemplate(lockedTransactionTemplate);
    }

    @Test
    void skillLockKeyIncludesSkillId() {
        assertThat(CacheNames.skillLock(9L)).isEqualTo("lock:skill:9");
    }

    @Test
    void executeInNewTransaction_supplierDelegatesWithSkillKeyAndTimeout() {
        when(lockedTransactionTemplate.executeInNewTransaction(eq(CacheNames.skillLock(9L)),
                eq(Duration.ofSeconds(5)), any(Supplier.class))).thenReturn("done");

        assertThat(template.executeInNewTransaction(9L, () -> "done")).isEqualTo("done");

        verify(lockedTransactionTemplate).executeInNewTransaction(eq(CacheNames.skillLock(9L)),
                eq(Duration.ofSeconds(5)), any(Supplier.class));
    }

    @Test
    void executeInNewTransaction_runnableDelegatesWithSkillKeyAndTimeout() {
        doAnswer(invocation -> {
            ((Runnable) invocation.getArgument(2)).run();
            return null;
        }).when(lockedTransactionTemplate).executeInNewTransactionWithoutResult(eq(CacheNames.skillLock(9L)),
                eq(Duration.ofSeconds(5)), any(Runnable.class));
        AtomicBoolean executed = new AtomicBoolean();

        template.executeInNewTransaction(9L, () -> executed.set(true));

        assertThat(executed).isTrue();
        verify(lockedTransactionTemplate).executeInNewTransactionWithoutResult(eq(CacheNames.skillLock(9L)),
                eq(Duration.ofSeconds(5)), any(Runnable.class));
    }

    @Test
    void executeInCurrentTransaction_delegatesWithSkillKeyAndTimeout() {
        when(lockedTransactionTemplate.executeInCurrentTransaction(eq(CacheNames.skillLock(9L)),
                eq(Duration.ofSeconds(5)), any(Supplier.class))).thenReturn("frozen");

        assertThat(template.executeInCurrentTransaction(9L, () -> "frozen")).isEqualTo("frozen");

        verify(lockedTransactionTemplate).executeInCurrentTransaction(eq(CacheNames.skillLock(9L)),
                eq(Duration.ofSeconds(5)), any(Supplier.class));
    }
}

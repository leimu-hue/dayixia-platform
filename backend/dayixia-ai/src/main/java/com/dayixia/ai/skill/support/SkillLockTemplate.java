package com.dayixia.ai.skill.support;

import com.dayixia.cache.CacheNames;
import com.dayixia.cache.lock.LockedTransactionTemplate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * 技能级缓存锁与事务边界适配。
 */
@Component
@RequiredArgsConstructor
public class SkillLockTemplate {

    private static final Duration WAIT_TIMEOUT = Duration.ofSeconds(5);

    private final LockedTransactionTemplate lockedTransactionTemplate;

    public <T> T executeInNewTransaction(Long skillId, Supplier<T> action) {
        return lockedTransactionTemplate.executeInNewTransaction(CacheNames.skillLock(skillId), WAIT_TIMEOUT, action);
    }

    public void executeInNewTransaction(Long skillId, Runnable action) {
        lockedTransactionTemplate.executeInNewTransactionWithoutResult(CacheNames.skillLock(skillId), WAIT_TIMEOUT,
                action);
    }

    public <T> T executeInCurrentTransaction(Long skillId, Supplier<T> action) {
        return lockedTransactionTemplate.executeInCurrentTransaction(CacheNames.skillLock(skillId), WAIT_TIMEOUT,
                action);
    }
}

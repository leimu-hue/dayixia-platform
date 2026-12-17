package com.dayixia.cache.lock;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证本地键控锁的并发获取与所有权释放。
 */
class LocalCacheLockTest {

    @Test
    void acquire_sameKeyRejectsConcurrentOwnerAndReleasesByToken() throws InterruptedException {
        LocalCacheLock lock = new LocalCacheLock();
        LockHandle first = lock.acquire("skill:1", Duration.ZERO);

        assertThat(first).isNotNull();
        assertThat(lock.acquire("skill:1", Duration.ZERO)).isNull();

        first.close();
        LockHandle second = lock.acquire("skill:1", Duration.ZERO);
        first.close();

        assertThat(second).isNotNull();
        assertThat(lock.acquire("skill:1", Duration.ZERO)).isNull();
        second.close();
        LockHandle third = lock.acquire("skill:1", Duration.ZERO);
        assertThat(third).isNotNull();
        third.close();
    }

    @Test
    void acquire_differentKeysDoNotBlock() throws InterruptedException {
        LocalCacheLock lock = new LocalCacheLock();
        LockHandle first = lock.acquire("skill:1", Duration.ZERO);

        LockHandle second = lock.acquire("skill:2", Duration.ZERO);
        assertThat(second).isNotNull();

        first.close();
        second.close();
    }
}

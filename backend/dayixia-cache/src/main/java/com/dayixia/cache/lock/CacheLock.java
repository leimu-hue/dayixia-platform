package com.dayixia.cache.lock;

import java.time.Duration;

/**
 * 按键互斥锁契约。
 */
public interface CacheLock {

    /**
     * 在指定等待时间内获取锁。
     *
     * @return 锁句柄；等待超时则返回 {@code null}
     */
    LockHandle acquire(String key, Duration waitTimeout) throws InterruptedException;
}

package com.dayixia.cache.lock;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

/**
 * 单实例键控锁；释放时校验持有令牌，防止过期句柄释放新锁。
 */
public class LocalCacheLock implements CacheLock {

    private static final long RETRY_NANOS = TimeUnit.MILLISECONDS.toNanos(10);

    private final Cache<String, String> owners = Caffeine.newBuilder().build();

    @Override
    public LockHandle acquire(String key, Duration waitTimeout) throws InterruptedException {
        String token = UUID.randomUUID().toString();
        long deadline = System.nanoTime() + Math.max(0, waitTimeout.toNanos());
        do {
            if (owners.asMap().putIfAbsent(key, token) == null) {
                return () -> owners.asMap().remove(key, token);
            }
            if (System.nanoTime() >= deadline) {
                return null;
            }
            LockSupport.parkNanos(Math.clamp(deadline - System.nanoTime(), 1, RETRY_NANOS));
            if (Thread.interrupted()) {
                throw new InterruptedException("Interrupted while acquiring cache lock");
            }
        } while (true);
    }
}

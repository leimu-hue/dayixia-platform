package com.dayixia.cache.lock;

/**
 * 表示缓存锁所有权的句柄。
 */
public interface LockHandle extends AutoCloseable {

    @Override
    void close();
}

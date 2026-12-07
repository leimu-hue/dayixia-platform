package com.dayixia.cache;

import com.dayixia.cache.model.CacheSpec;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.jspecify.annotations.NonNull;
import org.springframework.cache.caffeine.CaffeineCacheManager;

import java.util.concurrent.TimeUnit;

/**
 * 按缓存名套用规格的本地缓存管理器。
 *
 * <p>覆盖基类的缓存创建钩子：命中按名覆盖规格用覆盖值，否则回落全局默认；
 * 写后过期兜底漏清场景，与迁移前行为一致。
 */
public class NamedSpecCaffeineCacheManager extends CaffeineCacheManager {

    private final CacheProperties properties;

    public NamedSpecCaffeineCacheManager(CacheProperties properties) {
        this.properties = properties;
    }

    @Override
    protected Cache<Object, Object> createNativeCaffeineCache(@NonNull String name) {
        CacheSpec spec = properties.effectiveSpec(name);
        return Caffeine.newBuilder()
                .maximumSize(spec.maxSize())
                .expireAfterWrite(spec.ttlSeconds(), TimeUnit.SECONDS)
                .build();
    }
}

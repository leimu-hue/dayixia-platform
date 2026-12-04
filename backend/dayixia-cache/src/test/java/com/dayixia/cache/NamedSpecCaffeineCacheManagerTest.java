package com.dayixia.cache;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.cache.caffeine.CaffeineCache;

import com.github.benmanes.caffeine.cache.Cache;

/**
 * 按名缓存管理器规格套用测试（对应测试计划 2.3）。
 */
class NamedSpecCaffeineCacheManagerTest {

    private static NamedSpecCaffeineCacheManager manager(int maxSize, long ttlSeconds, Map<String, CacheProperties.CacheSpec> specs) {
        return new NamedSpecCaffeineCacheManager(new CacheProperties(maxSize, ttlSeconds, specs));
    }

    private static Cache<Object, Object> nativeCache(NamedSpecCaffeineCacheManager manager, String name) {
        return ((CaffeineCache) manager.getCache(name)).getNativeCache();
    }

    private static long ttlSeconds(Cache<Object, Object> cache) {
        return cache.policy().expireAfterWrite().orElseThrow().getExpiresAfter(TimeUnit.SECONDS);
    }

    private static long maxSize(Cache<Object, Object> cache) {
        return cache.policy().eviction().orElseThrow().getMaximum();
    }

    @Test
    void createCache_withNameOverride_appliesOverrideSpec() {
        NamedSpecCaffeineCacheManager manager = manager(0, 0,
                Map.of("auth-token-revoked", new CacheProperties.CacheSpec(null, 7200L)));

        Cache<Object, Object> cache = nativeCache(manager, "auth-token-revoked");

        assertThat(ttlSeconds(cache)).isEqualTo(7200L);
        assertThat(maxSize(cache)).isEqualTo(CacheProperties.DEFAULT_MAX_SIZE);
    }

    @Test
    void createCache_withoutOverride_appliesGlobalSpec() {
        NamedSpecCaffeineCacheManager manager = manager(500, 60, Map.of());

        Cache<Object, Object> cache = nativeCache(manager, "user");

        assertThat(ttlSeconds(cache)).isEqualTo(60L);
        assertThat(maxSize(cache)).isEqualTo(500);
    }

    @Test
    void createCache_unknownName_fallsBackToGlobalSpecWithoutError() {
        NamedSpecCaffeineCacheManager manager = manager(500, 60, Map.of());

        Cache<Object, Object> cache = nativeCache(manager, "not-configured");

        assertThat(ttlSeconds(cache)).isEqualTo(60L);
    }

    @Test
    void getCache_sameName_returnsSameInstance() {
        NamedSpecCaffeineCacheManager manager = manager(500, 60, Map.of());

        assertThat(manager.getCache("user")).isSameAs(manager.getCache("user"));
    }

    @Test
    void getCache_multipleNames_coexistWithOwnSpecs() {
        NamedSpecCaffeineCacheManager manager = manager(500, 60,
                Map.of("auth-token-revoked", new CacheProperties.CacheSpec(null, 7200L)));

        Cache<Object, Object> revoked = nativeCache(manager, "auth-token-revoked");
        Cache<Object, Object> user = nativeCache(manager, "user");
        Cache<Object, Object> revokedAt = nativeCache(manager, "user-revoked-at");

        assertThat(ttlSeconds(revoked)).isEqualTo(7200L);
        assertThat(ttlSeconds(user)).isEqualTo(60L);
        assertThat(ttlSeconds(revokedAt)).isEqualTo(60L);
    }
}

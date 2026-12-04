package com.dayixia.cache;

import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 缓存规格配置（dayixia.cache.*）：全局默认 + 按缓存名覆盖。
 *
 * <p>覆盖项字段为空表示回落全局默认；配置值非法（小于等于 0）同样回落默认值。
 */
@ConfigurationProperties(prefix = "dayixia.cache")
public record CacheProperties(int maxSize, long ttlSeconds, Map<String, CacheSpec> specs) {

    /** 缓存默认最大条数。 */
    public static final int DEFAULT_MAX_SIZE = 1000;

    /** 缓存默认写后过期秒数（5 分钟，漏清场景自愈）。 */
    public static final long DEFAULT_TTL_SECONDS = 300L;

    /** 单个缓存名的覆盖规格，字段为空表示回落全局默认。 */
    public record CacheSpec(Integer maxSize, Long ttlSeconds) {
    }

    public CacheProperties {
        maxSize = maxSize <= 0 ? DEFAULT_MAX_SIZE : maxSize;
        ttlSeconds = ttlSeconds <= 0 ? DEFAULT_TTL_SECONDS : ttlSeconds;
        specs = specs == null ? Map.of() : Map.copyOf(specs);
    }

    /**
     * 合并某缓存名的有效规格：覆盖项非空用覆盖值，缺失回落全局默认。
     *
     * @param cacheName 缓存名；为空视为无覆盖
     * @return 两字段均非空的有效规格
     */
    public CacheSpec effectiveSpec(String cacheName) {
        CacheSpec override = cacheName == null ? null : specs.get(cacheName);
        if (override == null) {
            return new CacheSpec(maxSize, ttlSeconds);
        }
        return new CacheSpec(
                override.maxSize() == null ? maxSize : override.maxSize(),
                override.ttlSeconds() == null ? ttlSeconds : override.ttlSeconds());
    }
}

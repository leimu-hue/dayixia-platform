package com.dayixia.user.impl.cache;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 用户缓存规格配置（dayixia.user.*）。
 */
@ConfigurationProperties(prefix = "dayixia.user")
public record UserCacheProperties(int cacheMaxSize, long cacheTtlSeconds) {

    /** 缓存默认最大条数。 */
    public static final int DEFAULT_MAX_SIZE = 1000;

    /** 缓存默认写后过期秒数（5 分钟，漏清场景自愈）。 */
    public static final long DEFAULT_TTL_SECONDS = 300L;

    public UserCacheProperties {
        cacheMaxSize = cacheMaxSize <= 0 ? DEFAULT_MAX_SIZE : cacheMaxSize;
        cacheTtlSeconds = cacheTtlSeconds <= 0 ? DEFAULT_TTL_SECONDS : cacheTtlSeconds;
    }
}

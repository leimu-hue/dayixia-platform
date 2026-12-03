package com.dayixia.user.impl.cache;

import java.util.concurrent.TimeUnit;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.cache.transaction.TransactionAwareCacheManagerProxy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.github.benmanes.caffeine.cache.Caffeine;

/**
 * 用户缓存配置（缓存实现的唯一配置点，换 Redis 仅替换本配置）。
 *
 * <p>本地 Caffeine 缓存：写后过期兜底漏清场景；事务感知包装使缓存写入与失效
 * 延迟到事务提交后执行，避免旧值回填。
 */
@Configuration
@EnableCaching
@EnableConfigurationProperties(UserCacheProperties.class)
public class UserCacheConfig {

    /** 用户相关缓存名，缓存键统一为 user:{userId} 形式。 */
    public static final String USER_CACHE = "user";

    @Bean
    public CacheManager cacheManager(UserCacheProperties properties) {
        CaffeineCacheManager cacheManager = new CaffeineCacheManager();
        cacheManager.setCaffeine(Caffeine.newBuilder()
                .maximumSize(properties.cacheMaxSize())
                .expireAfterWrite(properties.cacheTtlSeconds(), TimeUnit.SECONDS));
        return new TransactionAwareCacheManagerProxy(cacheManager);
    }
}

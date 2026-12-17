package com.dayixia.cache;

import com.dayixia.cache.lock.CacheLock;
import com.dayixia.cache.lock.LocalCacheLock;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.cache.autoconfigure.CacheAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.transaction.TransactionAwareCacheManagerProxy;
import org.springframework.context.annotation.Bean;

/**
 * 缓存基础设施自动装配（缓存实现的唯一配置点，换 Redis 仅替换 CacheManager bean）。
 *
 * <p>业务模块引入依赖即生效，无需组件扫描参与。本地 Caffeine 缓存：写后过期兜底漏清场景；
 * 事务感知包装使缓存写入与失效延迟到事务提交后执行，避免旧值回填。
 * 自定义 {@link CacheManager} bean 优先（缺省即用、覆盖即换）。
 */
@AutoConfiguration(before = CacheAutoConfiguration.class)
@EnableCaching
@EnableConfigurationProperties(CacheProperties.class)
public class DayixiaCacheAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(CacheLock.class)
    public CacheLock cacheLock() {
        return new LocalCacheLock();
    }

    @Bean
    @ConditionalOnMissingBean(CacheManager.class)
    public CacheManager cacheManager(CacheProperties properties) {
        return new TransactionAwareCacheManagerProxy(new NamedSpecCaffeineCacheManager(properties));
    }
}

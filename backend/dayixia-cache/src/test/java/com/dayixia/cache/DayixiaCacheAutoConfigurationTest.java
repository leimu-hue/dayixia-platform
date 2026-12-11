package com.dayixia.cache;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.transaction.TransactionAwareCacheManagerProxy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 缓存基础设施自动装配测试（对应测试计划 2.2）。
 */
class DayixiaCacheAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DayixiaCacheAutoConfiguration.class));

    private static void assertThatNoCacheManager(AssertableApplicationContext context) {
        assertThat(context).doesNotHaveBean(CacheManager.class);
    }

    @Test
    void cacheManager_registersTransactionAwareManager() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(CacheManager.class);
            assertThat(context.getBean(CacheManager.class)).isInstanceOf(TransactionAwareCacheManagerProxy.class);
        });
    }

    @Test
    void cacheManager_customManagerIsNotOverridden() {
        NamedSpecCaffeineCacheManager custom = new NamedSpecCaffeineCacheManager(new CacheProperties(0, 0, null));

        runner.withBean(CacheManager.class, () -> custom).run(context -> {
            assertThat(context).hasSingleBean(CacheManager.class);
            assertThat(context.getBean(CacheManager.class)).isSameAs(custom);
        });
    }

    @Test
    void cacheManager_coexistsWithConfigurationPropertiesScan() {
        runner.withUserConfiguration(ScannedConfig.class).run(context -> {
            assertThat(context).hasSingleBean(CacheProperties.class);
            assertThat(context).hasSingleBean(CacheManager.class);
        });
    }

    @Test
    void cacheManager_invalidConfig_stillStartsWithDefaultSpec() {
        runner.withPropertyValues("dayixia.cache.max-size=0", "dayixia.cache.ttl-seconds=-1").run(context -> {
            CacheProperties properties = context.getBean(CacheProperties.class);
            assertThat(properties.maxSize()).isEqualTo(CacheProperties.DEFAULT_MAX_SIZE);
            assertThat(properties.ttlSeconds()).isEqualTo(CacheProperties.DEFAULT_TTL_SECONDS);
            assertThat(context).hasSingleBean(CacheManager.class);
        });
    }

    @Test
    void cachedBean_secondCallServedFromCache() {
        runner.withUserConfiguration(CachedServiceConfig.class).run(context -> {
            CachedService service = context.getBean(CachedService.class);

            assertThat(service.load(1L)).isEqualTo("profile-1");
            assertThat(service.load(1L)).isEqualTo("profile-1");

            assertThat(service.calls()).isEqualTo(1);
        });
    }

    @Test
    void cacheManager_withoutAutoConfiguration_absent() {
        new ApplicationContextRunner().run(DayixiaCacheAutoConfigurationTest::assertThatNoCacheManager);
    }

    @Configuration(proxyBeanMethods = false)
    @ConfigurationPropertiesScan("com.dayixia")
    static class ScannedConfig {
    }

    @Configuration(proxyBeanMethods = false)
    static class CachedServiceConfig {

        @Bean
        CachedService cachedService() {
            return new CachedService();
        }
    }

    static class CachedService {

        private int calls;

        @Cacheable(cacheNames = CacheNames.USER, key = "'user:' + #userId")
        public String load(Long userId) {
            calls++;
            return "profile-" + userId;
        }

        int calls() {
            return calls;
        }
    }
}

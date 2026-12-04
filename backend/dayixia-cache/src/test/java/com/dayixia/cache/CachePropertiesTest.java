package com.dayixia.cache;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.dayixia.cache.CacheProperties.CacheSpec;

/**
 * 缓存规格绑定与合并测试（对应测试计划 2.1）。
 */
class CachePropertiesTest {

    @Nested
    @DisplayName("effectiveSpec 合并有效规格")
    class EffectiveSpec {

        @Test
        void effectiveSpec_noConfig_fallsBackToDefaults() {
            CacheProperties properties = new CacheProperties(0, 0, null);

            CacheSpec spec = properties.effectiveSpec("user");

            assertThat(spec.maxSize()).isEqualTo(CacheProperties.DEFAULT_MAX_SIZE);
            assertThat(spec.ttlSeconds()).isEqualTo(CacheProperties.DEFAULT_TTL_SECONDS);
        }

        @Test
        void effectiveSpec_nameOverride_mergesWithGlobalDefaults() {
            CacheProperties properties = new CacheProperties(0, 0,
                    Map.of("auth-token-revoked", new CacheSpec(null, 7200L)));

            CacheSpec spec = properties.effectiveSpec("auth-token-revoked");

            assertThat(spec.maxSize()).isEqualTo(CacheProperties.DEFAULT_MAX_SIZE);
            assertThat(spec.ttlSeconds()).isEqualTo(7200L);
        }

        @Test
        void effectiveSpec_uncoveredName_returnsGlobalSpec() {
            CacheProperties properties = new CacheProperties(500, 60,
                    Map.of("auth-token-revoked", new CacheSpec(null, 7200L)));

            CacheSpec spec = properties.effectiveSpec("user");

            assertThat(spec.maxSize()).isEqualTo(500);
            assertThat(spec.ttlSeconds()).isEqualTo(60L);
        }

        @ParameterizedTest(name = "cacheName={0}")
        @ValueSource(strings = {"", "unknown"})
        void effectiveSpec_unknownName_returnsGlobalSpec(String cacheName) {
            CacheProperties properties = new CacheProperties(500, 60, Map.of());

            assertThat(properties.effectiveSpec(cacheName).maxSize()).isEqualTo(500);
        }

        @Test
        void effectiveSpec_nullName_returnsGlobalSpecWithoutError() {
            CacheProperties properties = new CacheProperties(500, 60, Map.of());

            CacheSpec spec = properties.effectiveSpec(null);

            assertThat(spec.maxSize()).isEqualTo(500);
            assertThat(spec.ttlSeconds()).isEqualTo(60L);
        }

        @Test
        void effectiveSpec_partialOverride_fallsBackFieldWise() {
            CacheProperties properties = new CacheProperties(0, 0,
                    Map.of("user", new CacheSpec(500, null)));

            CacheSpec spec = properties.effectiveSpec("user");

            assertThat(spec.maxSize()).isEqualTo(500);
            assertThat(spec.ttlSeconds()).isEqualTo(CacheProperties.DEFAULT_TTL_SECONDS);
        }

        @Test
        void effectiveSpec_overrideSameAsGlobal_returnsSameValues() {
            CacheProperties properties = new CacheProperties(500, 60,
                    Map.of("user", new CacheSpec(500, 60L)));

            CacheSpec spec = properties.effectiveSpec("user");

            assertThat(spec.maxSize()).isEqualTo(500);
            assertThat(spec.ttlSeconds()).isEqualTo(60L);
        }

        @Test
        void effectiveSpec_emptyOverrideTable_returnsGlobalSpec() {
            CacheProperties properties = new CacheProperties(500, 60, Map.of());

            CacheSpec spec = properties.effectiveSpec("user");

            assertThat(spec.maxSize()).isEqualTo(500);
            assertThat(spec.ttlSeconds()).isEqualTo(60L);
        }
    }

    @Nested
    @DisplayName("构造默认值回落")
    class ConstructorDefaults {

        @ParameterizedTest(name = "maxSize={0}")
        @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
        void constructor_nonPositiveMaxSize_fallsBackToDefault(int maxSize) {
            CacheProperties properties = new CacheProperties(maxSize, 60, Map.of());

            assertThat(properties.maxSize()).isEqualTo(CacheProperties.DEFAULT_MAX_SIZE);
        }

        @ParameterizedTest(name = "ttlSeconds={0}")
        @ValueSource(longs = {0, -5, Long.MIN_VALUE})
        void constructor_nonPositiveTtl_fallsBackToDefault(long ttlSeconds) {
            CacheProperties properties = new CacheProperties(500, ttlSeconds, Map.of());

            assertThat(properties.ttlSeconds()).isEqualTo(CacheProperties.DEFAULT_TTL_SECONDS);
        }

        @Test
        void constructor_minimumPositiveTtl_isKept() {
            CacheProperties properties = new CacheProperties(500, 1, null);

            assertThat(properties.ttlSeconds()).isEqualTo(1L);
        }

        @Test
        void constructor_nullSpecs_normalizedToEmptyMap() {
            CacheProperties properties = new CacheProperties(500, 60, null);

            assertThat(properties.specs()).isEmpty();
        }
    }
}

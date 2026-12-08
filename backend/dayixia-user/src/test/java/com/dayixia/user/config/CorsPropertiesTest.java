package com.dayixia.user.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * 跨源白名单绑定测试：缺省为同源，显式配置即按来源放行。
 */
class CorsPropertiesTest {

    @Test
    void nullOrigins_treatedAsSameOrigin() {
        CorsProperties properties = new CorsProperties(null);

        assertThat(properties.allowedOrigins()).isEmpty();
        assertThat(properties.isSameOrigin()).isTrue();
    }

    @Test
    void configuredOrigins_notSameOrigin() {
        CorsProperties properties = new CorsProperties(List.of("https://dayixia.example.com"));

        assertThat(properties.allowedOrigins()).containsExactly("https://dayixia.example.com");
        assertThat(properties.isSameOrigin()).isFalse();
    }
}

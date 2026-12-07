package com.dayixia.user.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/**
 * 认证配置默认值回落与密钥校验测试（对应令牌治理 T1 / T2）。
 */
class AuthPropertiesTest {

    private static final String SECRET = "test-secret-key-with-at-least-32-characters!!";

    @Test
    void illegalValues_fallBackToDefaults() {
        AuthProperties properties = new AuthProperties(SECRET, 0L, -1L, 0, false);

        assertThat(properties.accessTokenExpireSeconds())
                .isEqualTo(AuthProperties.DEFAULT_ACCESS_TOKEN_EXPIRE_SECONDS)
                .isEqualTo(900L);
        assertThat(properties.refreshTokenExpireSeconds())
                .isEqualTo(AuthProperties.DEFAULT_REFRESH_TOKEN_EXPIRE_SECONDS)
                .isEqualTo(2_592_000L);
        assertThat(properties.loginAttemptThreshold())
                .isEqualTo(AuthProperties.DEFAULT_LOGIN_ATTEMPT_THRESHOLD)
                .isEqualTo(5);
    }

    @Test
    void configuredValues_kept() {
        AuthProperties properties = new AuthProperties(SECRET, 60L, 120L, 3, true);

        assertThat(properties.accessTokenExpireSeconds()).isEqualTo(60L);
        assertThat(properties.refreshTokenExpireSeconds()).isEqualTo(120L);
        assertThat(properties.loginAttemptThreshold()).isEqualTo(3);
        assertThat(properties.cookieSecure()).isTrue();
    }

    @Test
    void missingSecret_failsStartup() {
        assertThatThrownBy(() -> new AuthProperties(null, 900L, 2_592_000L, 5, false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("jwt-secret");
        assertThatThrownBy(() -> new AuthProperties("   ", 900L, 2_592_000L, 5, false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("jwt-secret");
    }

    @Test
    void shortSecret_failsStartup() {
        assertThatThrownBy(() -> new AuthProperties("too-short", 900L, 2_592_000L, 5, false))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 32");
    }
}

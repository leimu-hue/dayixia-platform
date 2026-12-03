package com.dayixia.user.impl.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 认证配置。
 *
 * <p>签名密钥由环境变量提供（禁止硬编码），缺失或过短时启动失败。
 */
@ConfigurationProperties(prefix = "dayixia.auth")
public record AuthProperties(String jwtSecret, long jwtExpireSeconds) {

    /** 令牌默认有效期：2 小时。 */
    public static final long DEFAULT_EXPIRE_SECONDS = 7200L;

    public AuthProperties {
        if (jwtSecret == null || jwtSecret.isBlank()) {
            throw new IllegalStateException("dayixia.auth.jwt-secret must be provided (env JWT_SECRET)");
        }
        // HS256 要求签名密钥不少于 256 位
        if (jwtSecret.length() < 32) {
            throw new IllegalStateException("dayixia.auth.jwt-secret must be at least 32 characters");
        }
        if (jwtExpireSeconds <= 0) {
            jwtExpireSeconds = DEFAULT_EXPIRE_SECONDS;
        }
    }
}

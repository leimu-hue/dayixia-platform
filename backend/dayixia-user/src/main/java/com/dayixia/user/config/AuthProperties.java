package com.dayixia.user.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 认证配置。
 *
 * <p>签名密钥由环境变量提供（禁止硬编码），缺失或过短时启动失败；访问令牌与刷新令牌寿命、
 * 登录失败限流阈值、Cookie 安全属性均在此集中声明，取值非法时回落默认值。
 * 登录失败计数窗口由缓存规格 {@code dayixia.cache.specs.auth-login-attempt.ttl-seconds} 决定。
 */
@ConfigurationProperties(prefix = "dayixia.auth")
public record AuthProperties(String jwtSecret,
                             long accessTokenExpireSeconds,
                             long refreshTokenExpireSeconds,
                             int loginAttemptThreshold,
                             boolean cookieSecure) {

    /**
     * 访问令牌默认寿命：15 分钟。
     */
    public static final long DEFAULT_ACCESS_TOKEN_EXPIRE_SECONDS = 900L;

    /**
     * 刷新令牌默认寿命：30 天。
     */
    public static final long DEFAULT_REFRESH_TOKEN_EXPIRE_SECONDS = 2_592_000L;

    /**
     * 登录失败默认阈值：5 次。
     */
    public static final int DEFAULT_LOGIN_ATTEMPT_THRESHOLD = 5;

    public AuthProperties {
        if (jwtSecret == null || jwtSecret.isBlank()) {
            throw new IllegalStateException("dayixia.auth.jwt-secret must be provided (env JWT_SECRET)");
        }
        // HS256 要求签名密钥不少于 256 位
        if (jwtSecret.length() < 32) {
            throw new IllegalStateException("dayixia.auth.jwt-secret must be at least 32 characters");
        }
        if (accessTokenExpireSeconds <= 0) {
            accessTokenExpireSeconds = DEFAULT_ACCESS_TOKEN_EXPIRE_SECONDS;
        }
        if (refreshTokenExpireSeconds <= 0) {
            refreshTokenExpireSeconds = DEFAULT_REFRESH_TOKEN_EXPIRE_SECONDS;
        }
        if (loginAttemptThreshold <= 0) {
            loginAttemptThreshold = DEFAULT_LOGIN_ATTEMPT_THRESHOLD;
        }
    }
}

package com.dayixia.ai.modelconfig.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 连通性测试配置（dayixia.ai.connectivity.*）。
 *
 * <p>超时由配置提供，避免把运行参数写死在代码里；未配置或非法值时回落到 10 秒。
 */
@ConfigurationProperties(prefix = "dayixia.ai.connectivity")
public record AiConnectivityProperties(Duration timeout) {

    /**
     * 默认单次测试超时：10 秒。
     */
    public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(10);

    public AiConnectivityProperties {
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            timeout = DEFAULT_TIMEOUT;
        }
    }
}

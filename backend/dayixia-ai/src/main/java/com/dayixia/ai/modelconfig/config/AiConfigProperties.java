package com.dayixia.ai.modelconfig.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Base64;

/**
 * AI 模块配置（dayixia.ai.*）。
 *
 * <p>API Key 加密主密钥由环境变量提供（禁止硬编码），必须是 Base64 编码的 32 字节；
 * 缺失、非法 Base64 或长度不符时构造期即抛异常，使服务启动失败。
 */
@ConfigurationProperties(prefix = "dayixia.ai")
public record AiConfigProperties(String configSecret) {

    /**
     * AES-256 主密钥长度：32 字节。
     */
    private static final int SECRET_BYTES = 32;

    public AiConfigProperties {
        if (configSecret == null || configSecret.isBlank()) {
            throw new IllegalStateException("dayixia.ai.config-secret must be provided (env AI_CONFIG_SECRET)");
        }
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(configSecret);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("dayixia.ai.config-secret must be valid Base64", e);
        }
        if (decoded.length != SECRET_BYTES) {
            throw new IllegalStateException("dayixia.ai.config-secret must decode to exactly 32 bytes");
        }
    }
}

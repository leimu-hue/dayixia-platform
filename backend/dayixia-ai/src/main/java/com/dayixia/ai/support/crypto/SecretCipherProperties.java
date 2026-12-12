package com.dayixia.ai.support.crypto;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Base64;

/**
 * 共享加解密主密钥配置（dayixia.ai.config-secret）。
 *
 * <p>密钥只来自部署环境，禁止硬编码；必须是 Base64 编码的 32 字节。
 * 缺失、非法 Base64 或长度不符时构造期即抛异常，使服务启动失败；
 * 错误信息只说明配置项名称，不包含密钥内容。
 *
 * @param configSecret Base64 编码的 32 字节主密钥
 */
@ConfigurationProperties(prefix = "dayixia.ai")
public record SecretCipherProperties(String configSecret) {

    private static final int SECRET_BYTES = 32;

    public SecretCipherProperties {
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

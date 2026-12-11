package com.dayixia.ai.modelconfig.crypto;

import com.dayixia.ai.support.crypto.SecretCipher;
import org.springframework.stereotype.Component;

/**
 * API Key 的加密、解密与脱敏。
 *
 * <p>加解密委托共享 {@link SecretCipher}，本类只保留模型配置所需的脱敏语义；
 * 任何方法都不记录明文或密文。
 */
@Component
public class ApiKeyCipher {

    private static final String MASK = "****";

    private final SecretCipher secretCipher;

    public ApiKeyCipher(SecretCipher secretCipher) {
        this.secretCipher = secretCipher;
    }

    /**
     * 加密 API Key。
     *
     * @param plainKey 明文密钥
     * @return Base64 密文（12 字节 IV + 密文与认证标签）
     * @throws IllegalStateException 加密器不可用
     */
    public String encrypt(String plainKey) {
        return secretCipher.encrypt(plainKey);
    }

    /**
     * 解密 API Key。
     *
     * @param cipherText Base64 密文
     * @return 明文密钥
     * @throws IllegalStateException 密文损坏或主密钥不匹配
     */
    public String decrypt(String cipherText) {
        return secretCipher.decrypt(cipherText);
    }

    /**
     * 脱敏：只保留末 4 位。
     *
     * @param cipherText 密文；空白表示未配置
     * @return 形如 ****3f9a 的脱敏值；未配置返回空串
     * @throws IllegalStateException 解密失败
     */
    public String mask(String cipherText) {
        if (cipherText == null || cipherText.isBlank()) {
            return "";
        }
        String plainKey = secretCipher.decrypt(cipherText);
        if (plainKey.length() <= 4) {
            return MASK;
        }
        return MASK + plainKey.substring(plainKey.length() - 4);
    }
}

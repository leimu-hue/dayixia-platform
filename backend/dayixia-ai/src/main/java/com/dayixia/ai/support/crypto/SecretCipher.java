package com.dayixia.ai.support.crypto;

import com.dayixia.common.crypto.AesGcm;
import org.springframework.stereotype.Component;

import java.util.Base64;

/**
 * 共享密钥加解密（AES-256-GCM）。
 *
 * <p>算法实现位于 {@link AesGcm}；本类只负责从部署配置解出主密钥并构造算法实例。
 * 密钥材料只在构造期读取一次；密文形态为 {@code Base64(IV || 密文与认证标签)}。
 * 任何方法都不记录明文、密文或主密钥。
 */
@Component
public final class SecretCipher {

    private final AesGcm aesGcm;

    public SecretCipher(SecretCipherProperties properties) {
        this.aesGcm = new AesGcm(Base64.getDecoder().decode(properties.configSecret()));
    }

    /**
     * 加密文本。
     *
     * @param plainText 明文；空白按空串处理，返回空串表示不配置
     * @return Base64 密文（12 字节 IV + 密文与认证标签）
     * @throws IllegalStateException 加密器不可用
     */
    public String encrypt(String plainText) {
        return aesGcm.encrypt(plainText);
    }

    /**
     * 解密文本。
     *
     * @param cipherText Base64 密文
     * @return 明文
     * @throws IllegalStateException 密文空白、损坏或主密钥不匹配
     */
    public String decrypt(String cipherText) {
        return aesGcm.decrypt(cipherText);
    }
}

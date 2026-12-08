package com.dayixia.ai.modelconfig.crypto;

import com.dayixia.ai.modelconfig.config.AiConfigProperties;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * API Key 的加密、解密与脱敏（AES-256-GCM）。
 *
 * <p>密钥材料只在构造期从配置读取一次；密文形态为 Base64(IV || 密文与认证标签)；
 * 任何方法都不记录明文或密文。
 */
@Component
public class ApiKeyCipher {

    private static final String ALGORITHM = "AES";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int KEY_BYTES = 32;
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int TAG_BYTES = TAG_BITS / 8;
    private static final String MASK = "****";

    private final SecretKey secretKey;
    private final SecureRandom random = new SecureRandom();

    public ApiKeyCipher(AiConfigProperties properties) {
        byte[] key = Base64.getDecoder().decode(properties.configSecret());
        if (key.length != KEY_BYTES) {
            throw new IllegalStateException("dayixia.ai.config-secret must decode to exactly 32 bytes");
        }
        this.secretKey = new SecretKeySpec(key, ALGORITHM);
    }

    /**
     * 加密 API Key。
     *
     * @param plainKey 明文密钥
     * @return Base64 密文（12 字节 IV + 密文与认证标签）
     * @throws IllegalStateException 加密器不可用
     */
    public String encrypt(String plainKey) {
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(TAG_BITS, iv));
            byte[] body = cipher.doFinal(plainKey.getBytes(StandardCharsets.UTF_8));
            byte[] sealed = new byte[iv.length + body.length];
            System.arraycopy(iv, 0, sealed, 0, iv.length);
            System.arraycopy(body, 0, sealed, iv.length, body.length);
            return Base64.getEncoder().encodeToString(sealed);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to encrypt api key", e);
        }
    }

    /**
     * 解密 API Key。
     *
     * @param cipherText Base64 密文
     * @return 明文密钥
     * @throws IllegalStateException 密文损坏或主密钥不匹配
     */
    public String decrypt(String cipherText) {
        if (cipherText == null || cipherText.isBlank()) {
            throw new IllegalStateException("Api key cipher is blank");
        }
        byte[] raw;
        try {
            raw = Base64.getDecoder().decode(cipherText);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Malformed api key cipher", e);
        }
        if (raw.length < IV_BYTES + TAG_BYTES) {
            throw new IllegalStateException("Malformed api key cipher");
        }
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(TAG_BITS, raw, 0, IV_BYTES));
            byte[] plain = cipher.doFinal(raw, IV_BYTES, raw.length - IV_BYTES);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to decrypt api key", e);
        }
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
        String plainKey = decrypt(cipherText);
        if (plainKey.length() <= 4) {
            return MASK;
        }
        return MASK + plainKey.substring(plainKey.length() - 4);
    }
}

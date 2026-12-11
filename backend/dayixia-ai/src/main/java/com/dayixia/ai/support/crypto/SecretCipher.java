package com.dayixia.ai.support.crypto;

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
 * 共享密钥加解密（AES-256-GCM）。
 *
 * <p>密钥材料只在构造期读取一次；密文形态为 {@code Base64(IV || 密文与认证标签)}。
 * 任何方法都不记录明文、密文或主密钥。
 */
@Component
public final class SecretCipher {

    private static final String ALGORITHM = "AES";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int TAG_BYTES = TAG_BITS / 8;

    private final SecretKey secretKey;
    private final SecureRandom random = new SecureRandom();

    public SecretCipher(SecretCipherProperties properties) {
        byte[] key = Base64.getDecoder().decode(properties.configSecret());
        this.secretKey = new SecretKeySpec(key, ALGORITHM);
    }

    /**
     * 加密文本。
     *
     * @param plainText 明文；空白按空串处理，返回空串表示不配置
     * @return Base64 密文（12 字节 IV + 密文与认证标签）
     * @throws IllegalStateException 加密器不可用
     */
    public String encrypt(String plainText) {
        if (plainText == null || plainText.isBlank()) {
            return "";
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(TAG_BITS, iv));
            byte[] body = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
            byte[] sealed = new byte[iv.length + body.length];
            System.arraycopy(iv, 0, sealed, 0, iv.length);
            System.arraycopy(body, 0, sealed, iv.length, body.length);
            return Base64.getEncoder().encodeToString(sealed);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to encrypt text", e);
        }
    }

    /**
     * 解密文本。
     *
     * @param cipherText Base64 密文
     * @return 明文
     * @throws IllegalStateException 密文空白、损坏或主密钥不匹配
     */
    public String decrypt(String cipherText) {
        if (cipherText == null || cipherText.isBlank()) {
            throw new IllegalStateException("Cipher text is blank");
        }
        byte[] raw;
        try {
            raw = Base64.getDecoder().decode(cipherText);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Malformed cipher text", e);
        }
        if (raw.length < IV_BYTES + TAG_BYTES) {
            throw new IllegalStateException("Malformed cipher text");
        }
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(TAG_BITS, raw, 0, IV_BYTES));
            byte[] plain = cipher.doFinal(raw, IV_BYTES, raw.length - IV_BYTES);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to decrypt text", e);
        }
    }
}

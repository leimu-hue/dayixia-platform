package com.dayixia.common.crypto;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AES-GCM 对称加解密（共享算法实现）。
 *
 * <p>密钥由调用方在构造期传入，本类不读取配置、不持久化，也不记录密钥、明文或密文。
 * 密文形态为 {@code Base64(IV || 密文与认证标签)}：12 字节随机 IV、128 位认证标签。
 * 支持 16 / 24 / 32 字节密钥，具体长度策略由调用方决定。
 */
public final class AesGcm {

    private static final String ALGORITHM = "AES";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;
    private static final int TAG_BYTES = TAG_BITS / 8;

    private final SecretKey secretKey;
    private final SecureRandom random = new SecureRandom();

    /**
     * @param key 16 / 24 / 32 字节密钥
     * @throws IllegalArgumentException 密钥为空或长度非法
     */
    public AesGcm(byte[] key) {
        if (key == null || (key.length != 16 && key.length != 24 && key.length != 32)) {
            throw new IllegalArgumentException("AES key must be 16, 24 or 32 bytes");
        }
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
     * @throws IllegalStateException 密文空白、损坏或密钥不匹配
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

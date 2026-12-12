package com.dayixia.common.crypto;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * SHA-256 摘要（共享算法实现）。
 *
 * <p>输出统一为 64 位小写十六进制。一次性摘要用 {@link #hex(byte[])} / {@link #hex(String)}，
 * 需要分段喂入时用 {@link #builder()}。
 */
public final class Sha256 {

    private static final String ALGORITHM = "SHA-256";

    private Sha256() {
    }

    /**
     * 计算文本摘要（按 UTF-8 编码）。
     *
     * @param content 文本内容
     * @return 64 位小写十六进制
     */
    public static String hex(String content) {
        return hex(content.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 计算字节内容摘要。
     *
     * @param content 字节内容
     * @return 64 位小写十六进制
     */
    public static String hex(byte[] content) {
        return HexFormat.of().formatHex(newDigest().digest(content));
    }

    /**
     * 创建分段摘要构建器。
     *
     * @return 新的构建器
     */
    public static Builder builder() {
        return new Builder();
    }

    private static MessageDigest newDigest() {
        try {
            return MessageDigest.getInstance(ALGORITHM);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by the JDK", e);
        }
    }

    /**
     * 分段摘要构建器，按调用顺序喂入内容。
     */
    public static final class Builder {

        private final MessageDigest digest = newDigest();

        private Builder() {
        }

        /**
         * 喂入文本（按 UTF-8 编码）。
         *
         * @param value 文本内容
         * @return 当前构建器
         */
        public Builder update(String value) {
            digest.update(value.getBytes(StandardCharsets.UTF_8));
            return this;
        }

        /**
         * 喂入字节内容。
         *
         * @param value 字节内容
         * @return 当前构建器
         */
        public Builder update(byte[] value) {
            digest.update(value);
            return this;
        }

        /**
         * 完成摘要。
         *
         * @return 64 位小写十六进制
         */
        public String hex() {
            return HexFormat.of().formatHex(digest.digest());
        }
    }
}

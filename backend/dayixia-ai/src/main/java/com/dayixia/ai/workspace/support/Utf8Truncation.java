package com.dayixia.ai.workspace.support;

import com.dayixia.ai.workspace.support.model.Utf8TruncationResult;

import java.nio.charset.StandardCharsets;

/**
 * UTF-8 字节安全截断，追加固定截断标记。
 */
public final class Utf8Truncation {

    /**
     * 固定截断标记。
     */
    public static final String MARKER = "\n[truncated]";

    private Utf8Truncation() {
    }

    /**
     * 将文本截断到不超过指定 UTF-8 字节数，截断时追加固定标记。
     *
     * @param content  原文，null 视为空串
     * @param limit 最大字节数
     * @return 截断结果与是否发生截断
     */
    public static Utf8TruncationResult truncate(String content, int limit) {
        String value = content == null ? "" : content;
        if (limit <= 0) {
            return new Utf8TruncationResult("", !value.isEmpty());
        }
        if (value.getBytes(StandardCharsets.UTF_8).length <= limit) {
            return new Utf8TruncationResult(value, false);
        }
        int markerBytes = MARKER.getBytes(StandardCharsets.UTF_8).length;
        int prefixLimit = Math.max(0, limit - markerBytes);
        String prefix = utf8Prefix(value, prefixLimit);
        if (prefix.isEmpty() && limit < markerBytes) {
            return new Utf8TruncationResult(utf8Prefix(MARKER, limit), true);
        }
        return new Utf8TruncationResult(prefix + MARKER, true);
    }

    /**
     * 按 UTF-8 字节上限截取前缀，不切断多字节字符。
     *
     * @param value    文本
     * @param maxBytes 字节上限
     * @return 前缀文本
     */
    public static String utf8Prefix(String value, int maxBytes) {
        if (value == null || value.isEmpty() || maxBytes <= 0) {
            return "";
        }
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        if (bytes.length <= maxBytes) {
            return value;
        }
        int chars = 0;
        int bytesUsed = 0;
        for (int index = 0; index < value.length(); ) {
            int codePoint = value.codePointAt(index);
            int charCount = Character.charCount(codePoint);
            int byteCount = new String(Character.toChars(codePoint)).getBytes(StandardCharsets.UTF_8).length;
            if (bytesUsed + byteCount > maxBytes) {
                break;
            }
            bytesUsed += byteCount;
            chars += charCount;
            index += charCount;
        }
        return value.substring(0, chars);
    }
}

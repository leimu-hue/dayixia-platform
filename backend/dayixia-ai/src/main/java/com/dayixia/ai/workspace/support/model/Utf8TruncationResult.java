package com.dayixia.ai.workspace.support.model;

/**
 * UTF-8 字节安全截断结果。
 *
 * @param content   截断后内容
 * @param truncated 是否发生截断
 */
public record Utf8TruncationResult(String content, boolean truncated) {
}

package com.dayixia.ai.runtime.api.model;

/**
 * 运行时工具调用结构。
 *
 * @param id        工具调用 ID
 * @param name      工具名
 * @param arguments 参数 JSON 文本
 */
public record ChatToolCall(String id, String name, String arguments) {
}

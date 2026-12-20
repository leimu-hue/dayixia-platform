package com.dayixia.ai.workspace.api.model;

/**
 * 消息中的工具调用结构项。
 *
 * @param id        工具调用 ID
 * @param name      工具名
 * @param arguments 调用参数 JSON 文本
 */
public record MessageToolCallVO(String id, String name, String arguments) {
}

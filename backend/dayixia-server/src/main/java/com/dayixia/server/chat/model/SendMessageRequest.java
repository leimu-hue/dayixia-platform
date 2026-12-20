package com.dayixia.server.chat.model;

/**
 * 发送消息请求体。
 *
 * @param content         消息正文
 * @param clientMessageId 可选幂等键
 */
public record SendMessageRequest(String content, String clientMessageId) {
}

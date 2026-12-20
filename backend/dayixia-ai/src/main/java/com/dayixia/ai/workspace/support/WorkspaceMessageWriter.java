package com.dayixia.ai.workspace.support;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * 消息结构化字段序列化：通知数据与工具调用 JSON。
 */
@Component
@RequiredArgsConstructor
public class WorkspaceMessageWriter {

    private final ObjectMapper objectMapper;

    /**
     * 序列化消息 JSON 字段。
     *
     * @param value 待序列化对象
     * @return 紧凑 JSON 文本
     * @throws IllegalStateException 序列化失败
     */
    public String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException e) {
            throw new IllegalStateException("Failed to serialize message JSON", e);
        }
    }
}

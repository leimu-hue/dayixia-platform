package com.dayixia.ai.workspace.support;

import com.dayixia.ai.workspace.api.model.MessageToolCallVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 消息 JSON 字段解析：工具调用列表与通知数据。
 *
 * <p>解析失败按空列表 / 空对象兜底并记 WARN，不因历史脏数据阻断消息列表与历史加载。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WorkspaceMessageCodec {

    private static final TypeReference<List<Map<String, Object>>> TOOL_CALL_LIST = new TypeReference<>() {
    };
    private static final TypeReference<Map<String, Object>> OBJECT_MAP = new TypeReference<>() {
    };

    private final ObjectMapper objectMapper;

    /**
     * 解析消息中的工具调用 JSON 数组。
     *
     * @param json 库内工具调用 JSON 文本
     * @return 工具调用列表；空白、非数组或解析失败返回空列表
     */
    public List<MessageToolCallVO> parseToolCalls(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<Map<String, Object>> parsed = objectMapper.readValue(json, TOOL_CALL_LIST);
            if (parsed == null) {
                return List.of();
            }
            List<MessageToolCallVO> result = new ArrayList<>(parsed.size());
            for (Map<String, Object> item : parsed) {
                if (item == null) {
                    continue;
                }
                result.add(new MessageToolCallVO(
                        stringValue(item.get("id")),
                        stringValue(item.get("name")),
                        stringValue(item.get("arguments"))));
            }
            return List.copyOf(result);
        } catch (JacksonException e) {
            log.warn("Failed to parse tool calls JSON length={}", json.length());
            return List.of();
        }
    }

    /**
     * 解析平台通知的结构化数据 JSON 对象。
     *
     * @param json 库内通知数据 JSON 文本
     * @return 可变通知数据对象；空白、非对象或解析失败返回空对象
     */
    public Map<String, Object> parseNoticeData(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            Map<String, Object> parsed = objectMapper.readValue(json, OBJECT_MAP);
            return parsed == null ? Map.of() : new LinkedHashMap<>(parsed);
        } catch (JacksonException e) {
            log.warn("Failed to parse notice data JSON length={}", json.length());
            return Map.of();
        }
    }

    private static String stringValue(Object value) {
        if (value == null) {
            return "";
        }
        return value instanceof String text ? text : String.valueOf(value);
    }
}

package com.dayixia.ai.agent.support;

import com.dayixia.ai.agent.api.enums.CompactionMode;
import com.dayixia.ai.agent.api.enums.CompactionTriggerType;
import com.dayixia.ai.agent.api.model.AgentCompactionConfig;
import com.dayixia.ai.agent.api.model.AgentCompactionUpdateRequest;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 智能体上下文压缩配置 JSON 编解码与校验。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AgentCompactionConfigCodec {

    private final ObjectMapper objectMapper;

    /**
     * 解码智能体压缩配置；空值或空对象返回默认配置。
     *
     * @param json 配置 JSON 文本
     * @return 压缩配置
     */
    public AgentCompactionConfig decode(String json) {
        if (json == null || json.isBlank()) {
            return AgentCompactionConfig.defaultConfig();
        }
        JsonNode node;
        try {
            node = objectMapper.readTree(json);
        } catch (JacksonException e) {
            log.warn("Failed to parse agent compaction config", e);
            return AgentCompactionConfig.defaultConfig();
        }
        if (node == null || !node.isObject() || node.isEmpty()) {
            return AgentCompactionConfig.defaultConfig();
        }
        if (!node.has("triggerType") && !node.has("triggerValue") && !node.has("compactionMode")
                && !node.has("windowSize") && !node.has("compactionPrompt")) {
            return AgentCompactionConfig.defaultConfig();
        }
        CompactionTriggerType triggerType = parseTriggerType(textOrNull(node, "triggerType"));
        int triggerValue = parseInteger(node, "triggerValue", 0);
        CompactionMode mode = parseMode(textOrNull(node, "compactionMode"));
        if (mode == null) {
            mode = CompactionMode.WINDOW;
        }
        int windowSize = parseInteger(node, "windowSize", 0);
        if (windowSize == 0) {
            windowSize = AgentCompactionConfig.DEFAULT_WINDOW_SIZE;
        }
        String prompt = normalizePrompt(textOrNull(node, "compactionPrompt"));
        AgentCompactionUpdateRequest request = new AgentCompactionUpdateRequest(triggerType,
                triggerType == null ? 0 : triggerValue, mode, windowSize, prompt);
        return validate(request);
    }

    /**
     * 校验并规范化压缩配置保存入参。
     *
     * @param request 保存入参
     * @return 规范后的压缩配置
     */
    public AgentCompactionConfig validate(AgentCompactionUpdateRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "compactionConfig");
        }
        return new AgentCompactionConfig(request.triggerType(), request.triggerValue(), request.compactionMode(),
                request.windowSize(), request.compactionPrompt());
    }

    /**
     * 编码压缩配置为固定字段顺序的 JSON 文本。
     *
     * @param config 压缩配置
     * @return JSON 文本
     */
    public String encode(AgentCompactionConfig config) {
        AgentCompactionConfig normalized = config == null ? AgentCompactionConfig.defaultConfig() : config;
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("triggerType", normalized.triggerType() == null ? null : normalized.triggerType().name());
        fields.put("triggerValue", normalized.triggerValue());
        fields.put("compactionMode", normalized.compactionMode() == null
                ? CompactionMode.WINDOW.name() : normalized.compactionMode().name());
        fields.put("windowSize", normalized.windowSize());
        fields.put("compactionPrompt", normalized.compactionPrompt() == null ? "" : normalized.compactionPrompt());
        try {
            return objectMapper.writeValueAsString(fields);
        } catch (JacksonException e) {
            throw new IllegalStateException("Failed to encode agent compaction config", e);
        }
    }

    private static String normalizePrompt(String prompt) {
        return prompt == null ? "" : prompt.strip();
    }

    private static String textOrNull(JsonNode node, String field) {
        if (node == null || !node.has(field) || node.get(field).isNull()) {
            return null;
        }
        JsonNode value = node.get(field);
        if (!value.isString()) {
            return value.asString();
        }
        return value.stringValue();
    }

    private static int parseInteger(JsonNode node, String field, int fallback) {
        if (node == null || !node.has(field) || node.get(field).isNull()) {
            return fallback;
        }
        JsonNode value = node.get(field);
        if (!value.isIntegralNumber()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, field);
        }
        return value.intValue();
    }

    private static CompactionTriggerType parseTriggerType(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        CompactionTriggerType type = CompactionTriggerType.ofCode(value);
        if (type == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "triggerType");
        }
        return type;
    }

    private static CompactionMode parseMode(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        CompactionMode mode = CompactionMode.ofCode(value);
        if (mode == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "compactionMode");
        }
        return mode;
    }
}

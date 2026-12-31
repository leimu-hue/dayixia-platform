package com.dayixia.ai.agent.api.model;

import com.dayixia.ai.agent.api.enums.CompactionMode;
import com.dayixia.ai.agent.api.enums.CompactionTriggerType;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.Max;

import java.nio.charset.StandardCharsets;

/**
 * 保存智能体压缩配置入参。
 *
 * @param triggerType      触发方式；null 表示不启用压缩
 * @param triggerValue     触发阈值
 * @param compactionMode   压缩方式；未启用时可省略
 * @param windowSize       保留窗口条数；未启用时可省略
 * @param compactionPrompt 模型压缩提示词
 */
public record AgentCompactionUpdateRequest(
        CompactionTriggerType triggerType,
        Integer triggerValue,
        CompactionMode compactionMode,
        Integer windowSize,
        String compactionPrompt) {

    public static final int DEFAULT_WINDOW_SIZE = AgentCompactionConfig.DEFAULT_WINDOW_SIZE;

    public AgentCompactionUpdateRequest {
        compactionPrompt = compactionPrompt == null ? "" : compactionPrompt.strip();
        if (triggerType == null) {
            compactionMode = compactionMode == null ? CompactionMode.WINDOW : compactionMode;
            windowSize = windowSize == null ? DEFAULT_WINDOW_SIZE : windowSize;
            if (windowSize <= 0) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "windowSize");
            }
            triggerValue = 0;
        } else {
            if (compactionMode == null) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "compactionMode");
            }
            if (compactionMode == CompactionMode.MODEL_SUMMARY) {
                if (windowSize == null || windowSize <= 0) {
                    windowSize = DEFAULT_WINDOW_SIZE;
                }
            } else if (windowSize == null || windowSize <= 0) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "windowSize");
            }
            if (triggerValue == null) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "triggerValue");
            }
            if (triggerType == CompactionTriggerType.CONTEXT_PERCENT) {
                if (triggerValue < 1 || triggerValue > 100) {
                    throw new BusinessException(ErrorCode.PARAM_INVALID, "triggerValue");
                }
            } else if (triggerValue <= 0) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "triggerValue");
            }
            if (compactionMode == CompactionMode.MODEL_SUMMARY && compactionPrompt.isBlank()) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "compactionPrompt");
            }
        }
    }

    /**
     * 校验压缩提示词 UTF-8 字节数，供 Bean Validation 的 {@link Max} 约束使用。
     *
     * @return 压缩提示词 UTF-8 字节数
     */
    @JsonIgnore
    @Max(value = AgentCompactionConfig.MAX_PROMPT_BYTES,
            message = "compactionPrompt must be at most 16384 UTF-8 bytes")
    public int getCompactionPromptUtf8Bytes() {
        return compactionPrompt == null ? 0 : compactionPrompt.getBytes(StandardCharsets.UTF_8).length;
    }
}

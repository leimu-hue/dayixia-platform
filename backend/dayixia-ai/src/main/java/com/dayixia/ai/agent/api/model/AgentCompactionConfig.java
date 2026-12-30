package com.dayixia.ai.agent.api.model;

import com.dayixia.ai.agent.api.enums.CompactionMode;
import com.dayixia.ai.agent.api.enums.CompactionTriggerType;
import com.dayixia.ai.modelconfig.api.model.ModelCallConfig;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;

/**
 * 智能体上下文压缩配置。
 *
 * @param triggerType     触发方式；null 表示不启用压缩
 * @param triggerValue    触发阈值：上下文百分比 1–100，或预估 token 数量
 * @param compactionMode  压缩方式
 * @param windowSize      保留窗口消息条数
 * @param compactionPrompt 模型压缩提示词；窗口压缩可为空串
 */
public record AgentCompactionConfig(
        CompactionTriggerType triggerType,
        int triggerValue,
        CompactionMode compactionMode,
        int windowSize,
        String compactionPrompt) {

    /**
     * 存量智能体默认 token 阈值。
     */
    public static final int DEFAULT_TOKEN_THRESHOLD = 24000;
    /**
     * 存量智能体默认保留窗口条数。
     */
    public static final int DEFAULT_WINDOW_SIZE = 40;
    /**
     * 压缩提示词 UTF-8 字节上限。
     */
    public static final int MAX_PROMPT_BYTES = 16 * 1024;

    public AgentCompactionConfig {
        compactionMode = compactionMode == null ? CompactionMode.WINDOW : compactionMode;
        compactionPrompt = compactionPrompt == null ? "" : compactionPrompt;
    }

    /**
     * 默认压缩配置：预估 token 阈值 24000、窗口压缩、保留 40 条。
     *
     * @return 默认配置
     */
    public static AgentCompactionConfig defaultConfig() {
        return new AgentCompactionConfig(CompactionTriggerType.TOKEN_COUNT, DEFAULT_TOKEN_THRESHOLD,
                CompactionMode.WINDOW, DEFAULT_WINDOW_SIZE, "");
    }

    /**
     * 换算有效 token 触发阈值。
     *
     * @param config      压缩配置，可为 null
     * @param modelConfig 模型运行配置
     * @return 有效阈值；未配置触发方式返回 0
     */
    public static int effectiveTokenThreshold(AgentCompactionConfig config, ModelCallConfig modelConfig) {
        if (config == null || config.triggerType() == null) {
            return 0;
        }
        if (config.triggerType() == CompactionTriggerType.TOKEN_COUNT) {
            if (config.triggerValue() <= 0) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "triggerValue");
            }
            return config.triggerValue();
        }
        if (config.triggerValue() < 1 || config.triggerValue() > 100) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "triggerValue");
        }
        Integer maxContext = modelConfig == null ? null : modelConfig.contextWindowTokens();
        if (maxContext == null || maxContext <= 0) {
            throw new BusinessException(ErrorCode.AGENT_COMPACTION_CONTEXT_REQUIRED);
        }
        long threshold = (long) maxContext * config.triggerValue() / 100L;
        return (int) Math.max(1L, threshold);
    }
}

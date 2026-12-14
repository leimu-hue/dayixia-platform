package com.dayixia.ai.agent.api.model;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * 保存智能体模型集合入参。
 *
 * @param modelIds       模型 ID 列表，至少 1 个，重复自动去重
 * @param defaultModelId 默认模型 ID，必须属于 {@code modelIds}
 */
public record AgentModelsUpdateRequest(
        @NotEmpty List<Long> modelIds,
        @NotNull Long defaultModelId) {
}

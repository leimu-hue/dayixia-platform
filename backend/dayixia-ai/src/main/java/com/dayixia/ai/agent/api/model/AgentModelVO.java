package com.dayixia.ai.agent.api.model;

/**
 * 智能体已绑定模型。
 *
 * @param modelId     模型 ID
 * @param modelName   模型展示名
 * @param channelName 所属通道名称，用于区分不同提供商的同名模型
 * @param isDefault   是否默认模型
 * @param status      模型状态库值：0-停用，1-启用
 */
public record AgentModelVO(Long modelId, String modelName, String channelName, boolean isDefault,
                           Integer status) {
}

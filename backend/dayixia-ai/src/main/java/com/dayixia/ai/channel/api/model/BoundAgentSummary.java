package com.dayixia.ai.channel.api.model;

/**
 * 绑定智能体摘要。
 *
 * <p>渠道列表每行最多一个绑定智能体，只返回 ID 与名称。
 *
 * @param agentId   智能体 ID
 * @param agentName 智能体名称
 */
public record BoundAgentSummary(
        Long agentId,
        String agentName) {
}

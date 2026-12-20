package com.dayixia.ai.agent.api;

import com.dayixia.ai.agent.api.model.AgentSpec;

/**
 * 运行时契约：按渠道账号或按 ID 解析智能体配置。
 *
 * <p>本轮实时解析，不做配置快照；模型、技能配置变更在下次解析生效。
 * 对话层解析后自行构造沙箱与工具上下文。
 */
public interface AgentSpecProvider {

    /**
     * 按渠道账号 ID 解析该账号当前绑定的智能体。
     *
     * @param channelAccountId 渠道账号 ID
     * @return 运行时智能体契约
     */
    AgentSpec resolveByChannelAccountId(Long channelAccountId);

    /**
     * 按智能体 ID 解析，供后续多智能体场景复用。
     *
     * @param agentId 智能体 ID
     * @return 运行时智能体契约
     */
    AgentSpec resolve(Long agentId);
}

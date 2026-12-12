package com.dayixia.ai.channel.api;

/**
 * 渠道账号绑定命令：由智能体模块实现。
 *
 * <p>渠道管理页通过本接口发起绑定 / 解绑；智能体校验与 {@code ai_agent_binding} 落库
 * 在智能体模块的事务内完成。
 */
public interface ChannelAccountBindingCommand {

    /**
     * 把渠道账号绑定到指定智能体；已有其他绑定在同一事务内替换。
     *
     * @param channelAccountId 渠道账号 ID
     * @param agentId          智能体 ID
     */
    void bind(Long channelAccountId, Long agentId);

    /**
     * 解除渠道账号的当前绑定；未绑定也返回成功。
     *
     * @param channelAccountId 渠道账号 ID
     */
    void unbind(Long channelAccountId);
}

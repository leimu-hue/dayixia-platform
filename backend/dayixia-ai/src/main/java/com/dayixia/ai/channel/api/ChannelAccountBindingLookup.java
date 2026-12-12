package com.dayixia.ai.channel.api;

import com.dayixia.ai.channel.api.model.BoundAgentSummary;

import java.util.Collection;
import java.util.Map;

/**
 * 渠道账号绑定摘要查询：由智能体模块实现，供渠道列表批量回填绑定智能体名称。
 */
public interface ChannelAccountBindingLookup {

    /**
     * 批量查询渠道账号当前绑定的智能体。
     *
     * @param channelAccountIds 渠道账号 ID 集合
     * @return 渠道账号 ID 到绑定摘要的映射；未绑定或智能体已删除的账号不在结果中
     */
    Map<Long, BoundAgentSummary> findBoundAgents(Collection<Long> channelAccountIds);
}

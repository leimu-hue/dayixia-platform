package com.dayixia.ai.agent.impl;

import com.dayixia.ai.agent.mapper.AiAgentBindingMapper;
import com.dayixia.ai.channel.api.ChannelAccountReferenceChecker;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Map;

/**
 * 渠道账号绑定引用计数：统计有效绑定，供渠道模块删除保护与列表标记。
 */
@Service
@RequiredArgsConstructor
public class AgentChannelAccountReferenceChecker implements ChannelAccountReferenceChecker {

    private final AiAgentBindingMapper bindingMapper;

    @Override
    public long countActiveByChannelAccountId(Long channelAccountId) {
        if (channelAccountId == null) {
            return 0;
        }
        return bindingMapper.countActiveByChannelAccountId(channelAccountId);
    }

    @Override
    public Map<Long, Long> countActiveByChannelAccountIds(Collection<Long> channelAccountIds) {
        return bindingMapper.countActiveByChannelAccountIds(channelAccountIds);
    }
}

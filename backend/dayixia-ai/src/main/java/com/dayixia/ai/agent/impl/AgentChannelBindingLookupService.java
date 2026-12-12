package com.dayixia.ai.agent.impl;

import com.dayixia.ai.agent.entity.AiAgent;
import com.dayixia.ai.agent.entity.AiAgentBinding;
import com.dayixia.ai.agent.mapper.AiAgentBindingMapper;
import com.dayixia.ai.agent.mapper.AiAgentMapper;
import com.dayixia.ai.channel.api.ChannelAccountBindingLookup;
import com.dayixia.ai.channel.api.model.BoundAgentSummary;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 渠道账号绑定摘要查询：批量回填绑定智能体名称，避免逐行查库。
 */
@Service
@RequiredArgsConstructor
public class AgentChannelBindingLookupService implements ChannelAccountBindingLookup {

    private final AiAgentBindingMapper bindingMapper;
    private final AiAgentMapper agentMapper;

    @Override
    public Map<Long, BoundAgentSummary> findBoundAgents(Collection<Long> channelAccountIds) {
        if (channelAccountIds == null || channelAccountIds.isEmpty()) {
            return Map.of();
        }
        List<AiAgentBinding> bindings = bindingMapper.selectActiveByChannelAccountIds(channelAccountIds);
        if (bindings.isEmpty()) {
            return Map.of();
        }
        Set<Long> agentIds = bindings.stream()
                .map(AiAgentBinding::getAgentId)
                .collect(Collectors.toSet());
        Map<Long, String> agentNames = agentMapper.selectNamesByIds(agentIds).stream()
                .filter(agent -> agent.getName() != null)
                .collect(Collectors.toMap(AiAgent::getId, AiAgent::getName, (first, second) -> first));
        Map<Long, BoundAgentSummary> result = new HashMap<>();
        for (AiAgentBinding binding : bindings) {
            String agentName = agentNames.get(binding.getAgentId());
            if (agentName != null) {
                result.put(binding.getChannelAccountId(),
                        new BoundAgentSummary(binding.getAgentId(), agentName));
            }
        }
        return result;
    }
}

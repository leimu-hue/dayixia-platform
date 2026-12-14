package com.dayixia.ai.agent.impl;

import com.dayixia.ai.agent.mapper.AiAgentModelMapper;
import com.dayixia.ai.modelconfig.api.ModelReferenceChecker;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collection;

/**
 * 模型引用计数：统计引用模型的未删除智能体，供模型 / 通道停用与删除保护。
 */
@Service
@RequiredArgsConstructor
public class AgentModelReferenceChecker implements ModelReferenceChecker {

    private final AiAgentModelMapper agentModelMapper;

    @Override
    public long countByModelId(Long modelId) {
        if (modelId == null) {
            return 0;
        }
        return agentModelMapper.countAgentsByModelId(modelId);
    }

    @Override
    public long countByModelIds(Collection<Long> modelIds) {
        if (modelIds == null || modelIds.isEmpty()) {
            return 0;
        }
        return agentModelMapper.countAgentsByModelIds(modelIds);
    }
}

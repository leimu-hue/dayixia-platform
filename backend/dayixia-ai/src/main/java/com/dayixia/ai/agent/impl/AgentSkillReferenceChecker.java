package com.dayixia.ai.agent.impl;

import com.dayixia.ai.agent.mapper.AiAgentSkillMapper;
import com.dayixia.ai.skill.api.SkillReferenceChecker;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 技能引用计数：统计挂载该技能的未删除智能体，供技能停用与删除保护。
 */
@Service
@RequiredArgsConstructor
public class AgentSkillReferenceChecker implements SkillReferenceChecker {

    private final AiAgentSkillMapper agentSkillMapper;

    @Override
    public long countBySkillId(Long skillId) {
        if (skillId == null) {
            return 0;
        }
        return agentSkillMapper.countAgentsBySkillId(skillId);
    }
}

package com.dayixia.ai.agent.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dayixia.ai.agent.entity.AiAgentSkill;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

/**
 * 智能体技能关系数据访问。
 */
public interface AiAgentSkillMapper extends BaseMapper<AiAgentSkill> {

    /**
     * 查询智能体的有效技能关系，按关系 ID 升序（即挂载顺序）。
     *
     * @param agentId 智能体 ID
     * @return 技能关系列表
     */
    default List<AiAgentSkill> selectActiveByAgentId(Long agentId) {
        return selectList(new LambdaQueryWrapper<AiAgentSkill>()
                .select(AiAgentSkill::getId, AiAgentSkill::getAgentId, AiAgentSkill::getSkillId,
                        AiAgentSkill::getSkillName)
                .eq(AiAgentSkill::getAgentId, agentId)
                .orderByAsc(AiAgentSkill::getId));
    }

    /**
     * 批量查询多个智能体的有效技能关系。
     *
     * @param agentIds 智能体 ID 集合
     * @return 技能关系列表；无关系的智能体不在结果中
     */
    default List<AiAgentSkill> selectActiveByAgentIds(Collection<Long> agentIds) {
        if (agentIds == null || agentIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapper<AiAgentSkill>()
                .select(AiAgentSkill::getAgentId, AiAgentSkill::getSkillId, AiAgentSkill::getSkillName)
                .in(AiAgentSkill::getAgentId, agentIds)
                .orderByAsc(AiAgentSkill::getId));
    }

    /**
     * 逻辑删除智能体的全部有效技能关系。
     *
     * @param agentId 智能体 ID
     * @return 受影响行数
     */
    default int logicalDeleteByAgentId(Long agentId) {
        return delete(new LambdaQueryWrapper<AiAgentSkill>()
                .eq(AiAgentSkill::getAgentId, agentId));
    }

    /**
     * 统计挂载该技能的未删除智能体数。
     *
     * @param skillId 技能 ID
     * @return 去重后的智能体数
     */
    @Select("SELECT COUNT(DISTINCT s.agent_id) FROM ai_agent_skill s "
            + "JOIN ai_agent a ON a.id = s.agent_id "
            + "WHERE s.skill_id = #{skillId} AND s.is_deleted = 0 AND a.is_deleted = 0")
    long countAgentsBySkillId(@Param("skillId") Long skillId);
}

package com.dayixia.ai.agent.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dayixia.ai.agent.entity.AiAgentTool;

import java.util.Collection;
import java.util.List;

/**
 * 智能体工具关系数据访问。
 */
public interface AiAgentToolMapper extends BaseMapper<AiAgentTool> {

    /**
     * 查询智能体的有效工具关系，按关系 ID 升序（即挂载顺序）。
     *
     * @param agentId 智能体 ID
     * @return 工具关系列表
     */
    default List<AiAgentTool> selectActiveByAgentId(Long agentId) {
        return selectList(new LambdaQueryWrapper<AiAgentTool>()
                .select(AiAgentTool::getId, AiAgentTool::getAgentId, AiAgentTool::getToolKey)
                .eq(AiAgentTool::getAgentId, agentId)
                .orderByAsc(AiAgentTool::getId));
    }

    /**
     * 批量查询多个智能体的有效工具关系。
     *
     * @param agentIds 智能体 ID 集合
     * @return 工具关系列表；无关系的智能体不在结果中
     */
    default List<AiAgentTool> selectActiveByAgentIds(Collection<Long> agentIds) {
        if (agentIds == null || agentIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapper<AiAgentTool>()
                .select(AiAgentTool::getAgentId, AiAgentTool::getToolKey)
                .in(AiAgentTool::getAgentId, agentIds)
                .orderByAsc(AiAgentTool::getId));
    }

    /**
     * 逻辑删除智能体的全部有效工具关系。
     *
     * @param agentId 智能体 ID
     * @return 受影响行数
     */
    default int logicalDeleteByAgentId(Long agentId) {
        return delete(new LambdaQueryWrapper<AiAgentTool>()
                .eq(AiAgentTool::getAgentId, agentId));
    }
}

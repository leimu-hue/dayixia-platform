package com.dayixia.ai.agent.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dayixia.ai.agent.entity.AiAgentModel;
import com.dayixia.common.enums.YesNo;

import java.util.List;

/**
 * 智能体模型关系数据访问（渠道绑定所需的最小集合）。
 */
public interface AiAgentModelMapper extends BaseMapper<AiAgentModel> {

    /**
     * 查询智能体的有效默认模型关系。
     *
     * @param agentId 智能体 ID
     * @return 默认模型关系；不存在返回 null
     */
    default AiAgentModel selectDefaultByAgentId(Long agentId) {
        List<AiAgentModel> rows = selectList(new LambdaQueryWrapper<AiAgentModel>()
                .select(AiAgentModel::getId, AiAgentModel::getAgentId, AiAgentModel::getModelId)
                .eq(AiAgentModel::getAgentId, agentId)
                .eq(AiAgentModel::getIsDefault, YesNo.YES)
                .orderByDesc(AiAgentModel::getId));
        return rows.isEmpty() ? null : rows.get(0);
    }
}

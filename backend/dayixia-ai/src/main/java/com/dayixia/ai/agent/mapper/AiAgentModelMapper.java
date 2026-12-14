package com.dayixia.ai.agent.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dayixia.ai.agent.entity.AiAgentModel;
import com.dayixia.common.enums.YesNo;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

/**
 * 智能体模型关系数据访问。
 */
public interface AiAgentModelMapper extends BaseMapper<AiAgentModel> {

    /**
     * 查询智能体的有效模型关系，按展示顺序、ID 升序。
     *
     * @param agentId 智能体 ID
     * @return 模型关系列表
     */
    default List<AiAgentModel> selectActiveByAgentId(Long agentId) {
        return selectList(new LambdaQueryWrapper<AiAgentModel>()
                .select(AiAgentModel::getId, AiAgentModel::getAgentId, AiAgentModel::getModelId,
                        AiAgentModel::getIsDefault, AiAgentModel::getSort)
                .eq(AiAgentModel::getAgentId, agentId)
                .orderByAsc(AiAgentModel::getSort)
                .orderByAsc(AiAgentModel::getId));
    }

    /**
     * 批量查询多个智能体的有效模型关系。
     *
     * @param agentIds 智能体 ID 集合
     * @return 模型关系列表；无关系的智能体不在结果中
     */
    default List<AiAgentModel> selectActiveByAgentIds(Collection<Long> agentIds) {
        if (agentIds == null || agentIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapper<AiAgentModel>()
                .select(AiAgentModel::getId, AiAgentModel::getAgentId, AiAgentModel::getModelId,
                        AiAgentModel::getIsDefault, AiAgentModel::getSort)
                .in(AiAgentModel::getAgentId, agentIds)
                .orderByAsc(AiAgentModel::getSort)
                .orderByAsc(AiAgentModel::getId));
    }

    /**
     * 查询智能体的有效默认模型关系。
     *
     * @param agentId 智能体 ID
     * @return 默认模型关系；不存在返回 null
     */
    default AiAgentModel selectDefaultByAgentId(Long agentId) {
        List<AiAgentModel> rows = selectList(new LambdaQueryWrapper<AiAgentModel>()
                .select(AiAgentModel::getId, AiAgentModel::getAgentId, AiAgentModel::getModelId,
                        AiAgentModel::getIsDefault)
                .eq(AiAgentModel::getAgentId, agentId)
                .eq(AiAgentModel::getIsDefault, YesNo.YES)
                .orderByDesc(AiAgentModel::getId));
        return rows.isEmpty() ? null : rows.get(0);
    }

    /**
     * 逻辑删除智能体的全部有效模型关系。
     *
     * @param agentId 智能体 ID
     * @return 受影响行数
     */
    default int logicalDeleteByAgentId(Long agentId) {
        return delete(new LambdaQueryWrapper<AiAgentModel>()
                .eq(AiAgentModel::getAgentId, agentId));
    }

    /**
     * 统计引用该模型的未删除智能体数。
     *
     * @param modelId 模型 ID
     * @return 去重后的智能体数
     */
    @Select("SELECT COUNT(DISTINCT m.agent_id) FROM ai_agent_model m "
            + "JOIN ai_agent a ON a.id = m.agent_id "
            + "WHERE m.model_id = #{modelId} AND m.is_deleted = 0 AND a.is_deleted = 0")
    long countAgentsByModelId(@Param("modelId") Long modelId);

    /**
     * 统计引用任一模型的未删除智能体数（按智能体去重）。
     *
     * @param modelIds 模型 ID 集合
     * @return 去重后的智能体数
     */
    @Select("<script>SELECT COUNT(DISTINCT m.agent_id) FROM ai_agent_model m "
            + "JOIN ai_agent a ON a.id = m.agent_id "
            + "WHERE m.is_deleted = 0 AND a.is_deleted = 0 AND m.model_id IN "
            + "<foreach collection='modelIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</script>")
    long countAgentsByModelIds(@Param("modelIds") Collection<Long> modelIds);
}

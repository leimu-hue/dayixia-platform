package com.dayixia.ai.agent.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dayixia.ai.agent.entity.AiAgent;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/**
 * 智能体数据访问（渠道绑定所需的最小集合）。
 */
public interface AiAgentMapper extends BaseMapper<AiAgent> {

    /**
     * 锁定智能体行。
     *
     * @param id 智能体 ID
     * @return 受影响行数；不存在或已删除返回 0
     */
    @Update("UPDATE ai_agent SET sort = sort WHERE id = #{id} AND is_deleted = 0")
    int lockById(@Param("id") Long id);

    /**
     * 按 ID 查未删除智能体。
     *
     * @param id 智能体 ID
     * @return 智能体；不存在返回 null
     */
    default AiAgent selectActiveById(Long id) {
        return selectById(id);
    }

    /**
     * 批量查询智能体 ID 与名称。
     *
     * @param ids 智能体 ID 集合
     * @return 仅含 ID 与名称的智能体列表
     */
    default List<AiAgent> selectNamesByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapper<AiAgent>()
                .select(AiAgent::getId, AiAgent::getName)
                .in(AiAgent::getId, ids));
    }
}

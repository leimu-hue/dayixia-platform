package com.dayixia.ai.agent.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.dayixia.ai.agent.entity.AiAgent;
import com.dayixia.common.enums.EnabledStatus;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/**
 * 智能体数据访问。
 *
 * <p>分页显式排除系统提示词与推荐问题等大字段；逻辑删除条件由 MyBatis-Plus 自动追加。
 */
public interface AiAgentMapper extends BaseMapper<AiAgent> {

    private static LambdaQueryWrapper<AiAgent> summaryColumns() {
        return new LambdaQueryWrapper<AiAgent>()
                .select(AiAgent::getId, AiAgent::getName, AiAgent::getDescription, AiAgent::getIcon,
                        AiAgent::getStatus, AiAgent::getSort, AiAgent::getUpdateTime);
    }

    /**
     * 按关键字、状态分页查询，按排序值、ID 升序。
     *
     * @param page    分页参数
     * @param keyword 名称或描述关键字，可为空
     * @param status  状态筛选，可为空
     * @return 分页结果
     */
    default IPage<AiAgent> selectPageByCondition(IPage<AiAgent> page, String keyword, EnabledStatus status) {
        LambdaQueryWrapper<AiAgent> wrapper = summaryColumns();
        if (status != null) {
            wrapper.eq(AiAgent::getStatus, status);
        }
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(condition -> condition
                    .like(AiAgent::getName, keyword)
                    .or()
                    .like(AiAgent::getDescription, keyword));
        }
        wrapper.orderByAsc(AiAgent::getSort).orderByAsc(AiAgent::getId);
        return selectPage(page, wrapper);
    }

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
     * 判断名称在未删除记录内是否已被占用。
     *
     * @param name      名称
     * @param excludeId 排除的智能体 ID（编辑场景），可为空
     * @return 已占用返回 true
     */
    default boolean existsByName(String name, Long excludeId) {
        LambdaQueryWrapper<AiAgent> wrapper = new LambdaQueryWrapper<AiAgent>()
                .eq(AiAgent::getName, name);
        if (excludeId != null) {
            wrapper.ne(AiAgent::getId, excludeId);
        }
        return selectCount(wrapper) > 0;
    }

    /**
     * 锁定智能体行。
     *
     * @param id 智能体 ID
     * @return 受影响行数；不存在或已删除返回 0
     */
    @Update("UPDATE ai_agent SET sort = sort WHERE id = #{id} AND is_deleted = 0")
    int lockById(@Param("id") Long id);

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

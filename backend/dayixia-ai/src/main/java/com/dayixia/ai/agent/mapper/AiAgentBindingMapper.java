package com.dayixia.ai.agent.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dayixia.ai.agent.entity.AiAgentBinding;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 智能体渠道绑定数据访问。
 */
public interface AiAgentBindingMapper extends BaseMapper<AiAgentBinding> {

    /**
     * 判断智能体是否存在有效渠道绑定。
     *
     * @param agentId 智能体 ID
     * @return 存在有效绑定返回 true
     */
    default boolean existsActiveByAgentId(Long agentId) {
        return selectCount(new LambdaQueryWrapper<AiAgentBinding>()
                .eq(AiAgentBinding::getAgentId, agentId)) > 0;
    }

    /**
     * 批量查询存在有效绑定的智能体 ID。
     *
     * @param agentIds 智能体 ID 集合
     * @return 存在有效绑定的智能体 ID
     */
    default List<Long> selectBoundAgentIds(Collection<Long> agentIds) {
        if (agentIds == null || agentIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapper<AiAgentBinding>()
                .select(AiAgentBinding::getAgentId)
                .in(AiAgentBinding::getAgentId, agentIds)
                .groupBy(AiAgentBinding::getAgentId))
                .stream()
                .map(AiAgentBinding::getAgentId)
                .toList();
    }

    /**
     * 统计智能体的有效渠道绑定数，用于停用 / 删除保护。
     *
     * @param agentId 智能体 ID
     * @return 有效绑定数
     */
    default long countActiveByAgentId(Long agentId) {
        return selectCount(new LambdaQueryWrapper<AiAgentBinding>()
                .eq(AiAgentBinding::getAgentId, agentId));
    }

    /**
     * 查询渠道账号的当前有效绑定。
     *
     * @param channelAccountId 渠道账号 ID
     * @return 有效绑定列表；用于检测脏数据多行
     */
    default List<AiAgentBinding> selectActiveByChannelAccountId(Long channelAccountId) {
        return selectList(new LambdaQueryWrapper<AiAgentBinding>()
                .select(AiAgentBinding::getId, AiAgentBinding::getAgentId, AiAgentBinding::getChannelAccountId)
                .eq(AiAgentBinding::getChannelAccountId, channelAccountId)
                .orderByDesc(AiAgentBinding::getId));
    }

    /**
     * 按渠道账号 ID 批量查询有效绑定。
     *
     * @param channelAccountIds 渠道账号 ID 集合
     * @return 有效绑定列表
     */
    default List<AiAgentBinding> selectActiveByChannelAccountIds(Collection<Long> channelAccountIds) {
        if (channelAccountIds == null || channelAccountIds.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapper<AiAgentBinding>()
                .select(AiAgentBinding::getId, AiAgentBinding::getAgentId, AiAgentBinding::getChannelAccountId)
                .in(AiAgentBinding::getChannelAccountId, channelAccountIds));
    }

    /**
     * 统计渠道账号的有效绑定数。
     *
     * @param channelAccountId 渠道账号 ID
     * @return 有效绑定数
     */
    default long countActiveByChannelAccountId(Long channelAccountId) {
        return selectCount(new LambdaQueryWrapper<AiAgentBinding>()
                .eq(AiAgentBinding::getChannelAccountId, channelAccountId));
    }

    /**
     * 批量统计渠道账号的有效绑定数。
     *
     * @param channelAccountIds 渠道账号 ID 集合
     * @return 渠道账号 ID 到绑定数的映射；无绑定的账号不在结果中
     */
    default Map<Long, Long> countActiveByChannelAccountIds(Collection<Long> channelAccountIds) {
        if (channelAccountIds == null || channelAccountIds.isEmpty()) {
            return Map.of();
        }
        QueryWrapper<AiAgentBinding> wrapper = new QueryWrapper<AiAgentBinding>()
                .select("channel_account_id AS channelAccountId", "COUNT(*) AS bindingCount")
                .in("channel_account_id", channelAccountIds)
                .groupBy("channel_account_id");
        Map<Long, Long> counts = new HashMap<>();
        for (Map<String, Object> row : selectMaps(wrapper)) {
            Object channelAccountId = row.get("channelAccountId");
            Object bindingCount = row.get("bindingCount");
            if (channelAccountId instanceof Number id && bindingCount instanceof Number count) {
                counts.put(id.longValue(), count.longValue());
            }
        }
        return counts;
    }

    /**
     * 逻辑删除渠道账号的当前有效绑定。
     *
     * @param channelAccountId 渠道账号 ID
     * @return 受影响行数
     */
    default int logicalDeleteByChannelAccountId(Long channelAccountId) {
        return delete(new LambdaQueryWrapper<AiAgentBinding>()
                .eq(AiAgentBinding::getChannelAccountId, channelAccountId));
    }
}

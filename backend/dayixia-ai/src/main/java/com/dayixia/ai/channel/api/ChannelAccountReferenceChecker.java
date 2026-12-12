package com.dayixia.ai.channel.api;

import java.util.Collection;
import java.util.Map;

/**
 * 渠道账号绑定引用计数：由智能体模块实现，供渠道模块做删除保护与列表标记。
 */
public interface ChannelAccountReferenceChecker {

    /**
     * 统计渠道账号的有效绑定数。
     *
     * @param channelAccountId 渠道账号 ID
     * @return 有效绑定数
     */
    long countActiveByChannelAccountId(Long channelAccountId);

    /**
     * 批量统计渠道账号的有效绑定数，按账号分组。
     *
     * @param channelAccountIds 渠道账号 ID 集合
     * @return 渠道账号 ID 到绑定数的映射；无绑定的账号不在结果中
     */
    Map<Long, Long> countActiveByChannelAccountIds(Collection<Long> channelAccountIds);
}

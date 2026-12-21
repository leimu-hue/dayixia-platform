package com.dayixia.ai.channel.api;

import com.dayixia.ai.channel.api.model.ChannelAccessIdentity;
import com.dayixia.ai.channel.api.model.ChannelAccessibleAccount;
import com.dayixia.ai.channel.api.model.ChannelAccountAvailability;

import java.util.List;

/**
 * 渠道身份策略契约：统一回答当前身份可用哪些渠道以及能否使用指定渠道。
 *
 * <p>规则实现与数据来源在渠道模块内部可替换；项目、会话与对话编排只依赖本接口。
 */
public interface ChannelAccessPolicy {

    /**
     * 查询当前身份可用的已启用渠道账号。
     *
     * @param identity 当前身份快照
     * @return 按渠道类型、排序值、账号 ID 升序排列的可用渠道列表；无可用渠道返回空列表
     */
    List<ChannelAccessibleAccount> listAccessible(ChannelAccessIdentity identity);

    /**
     * 校验当前身份能否使用指定渠道账号。
     *
     * @param identity        当前身份快照
     * @param channelAccountId 目标渠道账号 ID
     * @return 已启用且身份允许使用的渠道账号可用性快照
     */
    ChannelAccountAvailability requireAccessible(ChannelAccessIdentity identity, Long channelAccountId);
}

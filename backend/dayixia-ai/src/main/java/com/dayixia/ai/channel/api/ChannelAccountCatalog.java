package com.dayixia.ai.channel.api;

import com.dayixia.ai.channel.api.model.ChannelAccountAvailability;

/**
 * 渠道账号运行契约：供智能体模块读取账号可用性与加锁。
 *
 * <p>实现类在渠道模块；智能体模块只依赖本接口，不直接访问渠道账号表。
 */
public interface ChannelAccountCatalog {

    /**
     * 按 ID 查未删除账号的可用性。
     *
     * @param id 渠道账号 ID
     * @return 可用性；账号不存在返回 null
     */
    ChannelAccountAvailability checkAvailable(Long id);

    /**
     * 按类型与账号标识查未删除账号的可用性。
     *
     * @param channelType 渠道类型
     * @param accountKey  账号标识
     * @return 可用性；账号不存在返回 null
     */
    ChannelAccountAvailability checkAvailable(String channelType, String accountKey);

    /**
     * 锁定账号行，用于绑定等需要串行化的引用操作。
     *
     * @param id 渠道账号 ID
     */
    void lockForReference(Long id);
}

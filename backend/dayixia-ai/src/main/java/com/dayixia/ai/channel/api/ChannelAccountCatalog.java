package com.dayixia.ai.channel.api;

import com.dayixia.ai.channel.api.model.ChannelAccountAvailability;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;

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
     * 锁定账号行，用于绑定等需要串行化的引用操作。
     *
     * @param id 渠道账号 ID
     */
    void lockForReference(Long id);

    /**
     * 校验渠道账号存在且可用，统一抛出未找到 / 不可用错误。
     *
     * @param catalog 渠道账号目录
     * @param id      渠道账号 ID
     * @return 可用性快照
     */
    static ChannelAccountAvailability requireAvailable(ChannelAccountCatalog catalog, Long id) {
        ChannelAccountAvailability availability = catalog.checkAvailable(id);
        if (availability == null) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_NOT_FOUND, id);
        }
        if (!availability.available()) {
            throw new BusinessException(ErrorCode.CHANNEL_ACCOUNT_NOT_AVAILABLE, id);
        }
        return availability;
    }
}

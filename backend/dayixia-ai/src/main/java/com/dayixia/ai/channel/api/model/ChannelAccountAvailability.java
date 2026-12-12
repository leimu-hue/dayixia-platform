package com.dayixia.ai.channel.api.model;

/**
 * 渠道账号可用性快照。
 *
 * <p>供智能体模块在绑定与运行时判断账号是否存在、是否启用，不携带凭证信息。
 *
 * @param id          渠道账号 ID
 * @param channelType 渠道类型
 * @param accountKey  账号标识
 * @param displayName 展示名
 * @param status      状态库值：0-停用，1-启用
 * @param available   是否可用
 */
public record ChannelAccountAvailability(
        Long id,
        String channelType,
        String accountKey,
        String displayName,
        Integer status,
        boolean available) {
}

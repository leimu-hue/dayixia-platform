package com.dayixia.ai.channel.api.model;

/**
 * 渠道账号分页查询条件。
 *
 * @param page        页码
 * @param size        页大小
 * @param channelType 渠道类型
 * @param status      状态库值：0-停用，1-启用
 * @param keyword     账号标识或展示名关键字
 */
public record ChannelAccountPageQuery(
        Integer page,
        Integer size,
        String channelType,
        Integer status,
        String keyword) {
}

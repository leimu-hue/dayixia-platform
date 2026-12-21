package com.dayixia.ai.channel.api.model;

/**
 * 身份可用渠道投影：只包含渠道账号元数据与默认标记，不携带凭证信息。
 *
 * @param id          渠道账号 ID
 * @param channelType 渠道类型
 * @param accountKey  账号标识
 * @param displayName 展示名
 * @param isDefault   是否为当前身份的默认渠道
 */
public record ChannelAccessibleAccount(
        Long id,
        String channelType,
        String accountKey,
        String displayName,
        boolean isDefault) {
}

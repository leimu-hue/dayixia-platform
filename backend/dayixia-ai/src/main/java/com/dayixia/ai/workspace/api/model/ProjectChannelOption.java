package com.dayixia.ai.workspace.api.model;

/**
 * 项目可用入口渠道选项。
 *
 * @param id          渠道账号 ID
 * @param channelType 渠道类型
 * @param accountKey  账号标识
 * @param displayName 展示名
 * @param isDefault   是否为当前身份的默认渠道
 */
public record ProjectChannelOption(
        Long id,
        String channelType,
        String accountKey,
        String displayName,
        boolean isDefault) {
}

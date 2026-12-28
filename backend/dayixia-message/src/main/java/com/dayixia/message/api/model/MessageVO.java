package com.dayixia.message.api.model;

/**
 * 平台消息出参对象。
 *
 * @param id         消息 ID
 * @param channel    渠道：PLATFORM / EMAIL
 * @param bizType    业务类型
 * @param bizId      业务关联 ID
 * @param title      标题
 * @param content    正文
 * @param read       是否已读
 * @param createTime 创建时间，yyyy-MM-dd HH:mm:ss
 */
public record MessageVO(
        Long id,
        String channel,
        String bizType,
        Long bizId,
        String title,
        String content,
        boolean read,
        String createTime) {
}

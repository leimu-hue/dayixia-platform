package com.dayixia.ai.workspace.api.model;

/**
 * 会话出参。
 *
 * @param id            会话 ID
 * @param title         会话标题
 * @param status        会话状态代码：ACTIVE / HISTORY
 * @param lastMessageAt 最近消息时间，yyyy-MM-dd HH:mm:ss；无消息为 null
 * @param createTime    创建时间，yyyy-MM-dd HH:mm:ss
 * @param updateTime    更新时间，yyyy-MM-dd HH:mm:ss
 */
public record SessionVO(
        Long id,
        String title,
        String status,
        String lastMessageAt,
        String createTime,
        String updateTime) {
}

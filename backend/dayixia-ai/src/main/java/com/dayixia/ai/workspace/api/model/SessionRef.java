package com.dayixia.ai.workspace.api.model;

import com.dayixia.ai.workspace.api.enums.SessionStatus;

/**
 * 进行中会话引用（渠道账号 ID 与状态）。
 *
 * @param sessionId        会话 ID
 * @param projectId        项目 ID
 * @param channelAccountId 渠道账号 ID
 * @param status           会话状态
 */
public record SessionRef(Long sessionId, Long projectId, Long channelAccountId, SessionStatus status) {
}

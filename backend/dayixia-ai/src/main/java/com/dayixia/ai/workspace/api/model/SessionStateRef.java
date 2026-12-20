package com.dayixia.ai.workspace.api.model;

import com.dayixia.ai.workspace.api.enums.SessionStatus;

/**
 * 会话状态批量投影。
 *
 * @param sessionId 会话 ID
 * @param status    会话状态
 */
public record SessionStateRef(Long sessionId, SessionStatus status) {
}

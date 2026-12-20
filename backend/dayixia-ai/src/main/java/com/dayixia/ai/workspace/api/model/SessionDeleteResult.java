package com.dayixia.ai.workspace.api.model;

/**
 * 删除会话结果：项目当前进行中会话 ID。
 *
 * @param activeSessionId 删除后项目当前进行中会话 ID
 */
public record SessionDeleteResult(Long activeSessionId) {
}

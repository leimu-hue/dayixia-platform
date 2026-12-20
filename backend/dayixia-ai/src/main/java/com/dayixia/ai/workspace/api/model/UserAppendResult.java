package com.dayixia.ai.workspace.api.model;

import com.dayixia.ai.workspace.entity.AiMessage;

/**
 * 追加用户输入结果：幂等键冲突时 duplicate=true 并返回已有消息。
 *
 * @param message   已落库或已存在的用户输入消息实体
 * @param duplicate 是否命中幂等键冲突并返回已有消息
 */
public record UserAppendResult(AiMessage message, boolean duplicate) {
}

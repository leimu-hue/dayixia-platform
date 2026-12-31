package com.dayixia.ai.runtime.api.model;

import java.util.List;

/**
 * 一轮对话运行时结果。
 *
 * @param userMessageId 本轮由会话顾问落库的用户输入消息 ID
 * @param steps         按发生顺序的步骤
 * @param usages        按实际模型调用记录的用量
 */
public record ChatRoundResult(Long userMessageId, List<ChatStep> steps, List<ModelUsage> usages) {

    public ChatRoundResult {
        steps = steps == null ? List.of() : List.copyOf(steps);
        usages = usages == null ? List.of() : List.copyOf(usages);
    }
}

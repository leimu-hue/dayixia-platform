package com.dayixia.ai.runtime.api.model;

import java.util.List;

/**
 * 一轮对话运行时结果。
 *
 * @param steps  按发生顺序的步骤
 * @param usages 按实际模型调用记录的用量
 */
public record ChatRoundResult(List<ChatStep> steps, List<ModelUsage> usages) {

    public ChatRoundResult {
        steps = steps == null ? List.of() : List.copyOf(steps);
        usages = usages == null ? List.of() : List.copyOf(usages);
    }
}

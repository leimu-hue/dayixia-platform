package com.dayixia.ai.workspace.api.model;

/**
 * 历史回放技能结果重读结果。
 *
 * @param available 原内容是否可用
 * @param content   重读正文或不可用占位文本
 */
public record SkillReplayResult(boolean available, String content) {
}

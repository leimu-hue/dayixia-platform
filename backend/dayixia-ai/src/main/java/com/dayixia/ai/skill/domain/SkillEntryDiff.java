package com.dayixia.ai.skill.domain;

/**
 * 技能入口正文的差异结果。
 *
 * @param changed   正文是否变化
 * @param text      差异文本
 * @param truncated 差异文本是否被截断
 */
public record SkillEntryDiff(boolean changed, String text, boolean truncated) {
}

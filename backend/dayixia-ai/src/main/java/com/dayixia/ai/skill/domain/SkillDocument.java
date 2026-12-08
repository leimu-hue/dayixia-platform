package com.dayixia.ai.skill.domain;

/**
 * 解析结果：frontmatter 与指令正文。
 *
 * @param frontmatter frontmatter 字段
 * @param content     指令正文（已去首尾空白）
 */
public record SkillDocument(SkillFrontmatter frontmatter, String content) {
}

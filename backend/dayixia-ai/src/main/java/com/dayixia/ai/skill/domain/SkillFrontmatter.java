package com.dayixia.ai.skill.domain;

/**
 * 解析后的 frontmatter 字段。
 *
 * @param name         技能名称，kebab-case，全局唯一标识
 * @param description  路由描述，已去首尾空白
 * @param whenToUse    使用提示，缺省为空串
 * @param metadataJson 元数据的紧凑 JSON 文本，缺省为 {@code {}}
 */
public record SkillFrontmatter(String name, String description, String whenToUse, String metadataJson) {
}

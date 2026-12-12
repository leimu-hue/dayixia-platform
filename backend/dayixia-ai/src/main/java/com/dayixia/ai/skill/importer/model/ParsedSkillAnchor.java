package com.dayixia.ai.skill.importer.model;

/**
 * 锚点说明文件解析结果；名称为空表示不可解析。
 *
 * @param name    说明文件中的技能名称
 * @param message 解析失败的技术说明
 */
public record ParsedSkillAnchor(String name, String message) {
}

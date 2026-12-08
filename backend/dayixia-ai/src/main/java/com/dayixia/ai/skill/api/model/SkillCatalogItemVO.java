package com.dayixia.ai.skill.api.model;

/**
 * 技能目录条目：只暴露名称与描述，正文与资源路径不进目录。
 */
public record SkillCatalogItemVO(String name, String description) {
}

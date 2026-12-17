package com.dayixia.ai.skill.api.model;

/**
 * 已启用并发布的技能摘要。
 *
 * @param id          技能 ID
 * @param name        技能名称
 * @param description 技能描述
 * @param sort        排序值
 * @param versionId   当前已发布版本 ID
 * @param revision    当前已发布修订号
 */
public record SkillPublishedSummary(Long id, String name, String description, Integer sort, Long versionId,
                                    Integer revision) {
}

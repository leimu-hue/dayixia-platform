package com.dayixia.ai.skill.api.event;

/**
 * 技能删除后的领域事件。
 *
 * @param skillId   被删除的技能 ID
 * @param skillName 被删除技能的名称
 */
public record SkillDeletedEvent(Long skillId, String skillName) {
}

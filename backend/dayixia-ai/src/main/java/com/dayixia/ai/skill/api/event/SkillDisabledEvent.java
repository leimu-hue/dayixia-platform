package com.dayixia.ai.skill.api.event;

/**
 * 技能停用后的领域事件。
 *
 * @param skillId   被停用的技能 ID
 * @param skillName 被停用技能的名称
 */
public record SkillDisabledEvent(Long skillId, String skillName) {
}

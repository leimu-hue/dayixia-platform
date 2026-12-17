package com.dayixia.ai.skill.api.model;

/**
 * 技能版本的轻量身份及状态信息。
 *
 * @param id       版本 ID
 * @param skillId  所属技能 ID
 * @param revision 修订号
 * @param status   发布状态
 * @param deleted  是否已删除
 */
public record SkillVersionIdentity(Long id, Long skillId, Integer revision, String status, boolean deleted) {
}

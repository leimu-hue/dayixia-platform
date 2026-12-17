package com.dayixia.ai.skill.api.model;

/**
 * 版本对比中展示的版本摘要。
 *
 * @param id          版本 ID
 * @param revision    修订号
 * @param status      发布状态
 * @param description 技能描述
 */
public record SkillVersionSummaryVO(Long id, Integer revision, String status, String description) {
}

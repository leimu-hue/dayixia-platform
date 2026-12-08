package com.dayixia.ai.skill.api.model;

/**
 * 技能分页查询条件。
 *
 * <p>分页参数越界不在本对象内纠正，由 SkillService 统一走 {@code PageParams.normalize}。
 */
public record SkillPageQuery(Integer page, Integer size, String keyword, Integer status, String sourceType) {
}

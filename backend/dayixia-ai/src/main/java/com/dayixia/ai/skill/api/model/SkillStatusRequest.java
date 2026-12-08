package com.dayixia.ai.skill.api.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * 技能启停入参。
 *
 * @param status 目标状态：0-停用，1-启用
 */
public record SkillStatusRequest(@NotNull @Min(0) @Max(1) Integer status) {
}

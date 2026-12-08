package com.dayixia.ai.skill.api.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * 技能元数据编辑入参。
 *
 * <p>名称、正文、资源与来源不可通过本接口修改；字段为 null 表示不修改。
 */
public record SkillUpdateRequest(
        @Size(min = 1, max = 1024) String description,
        @Size(max = 2048) String whenToUse,
        @Min(0) @Max(9999) Integer sort) {
}

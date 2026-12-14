package com.dayixia.ai.agent.api.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 保存智能体基本信息入参。
 *
 * @param name        名称，1–64 字符，未删除记录内唯一
 * @param description 简介，0–512 字符
 * @param icon        图标 key 或 emoji，0–64 字符
 * @param sort        排序值 0–9999
 */
public record AgentBasicUpdateRequest(
        @NotBlank @Size(max = 64) String name,
        @Size(max = 512) String description,
        @Size(max = 64) String icon,
        @Min(0) @Max(9999) Integer sort) {
}

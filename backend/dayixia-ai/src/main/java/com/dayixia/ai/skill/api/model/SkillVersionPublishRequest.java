package com.dayixia.ai.skill.api.model;

import jakarta.validation.constraints.Size;

/**
 * 发布技能编辑版本的请求。
 *
 * @param note 发布说明，最多 255 个字符
 */
public record SkillVersionPublishRequest(@Size(max = 255) String note) {
}

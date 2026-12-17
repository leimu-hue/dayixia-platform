package com.dayixia.ai.skill.api.model;

/**
 * 确保技能存在编辑版本的请求。
 *
 * @param baseVersionId 编辑版本的基础版本 ID；为空时使用当前已发布版本
 * @param overwrite     是否覆盖现有编辑版本
 */
public record SkillEditVersionEnsureRequest(Long baseVersionId, Boolean overwrite) {
}

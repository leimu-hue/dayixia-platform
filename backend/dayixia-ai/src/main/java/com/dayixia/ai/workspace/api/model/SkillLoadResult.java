package com.dayixia.ai.workspace.api.model;

import com.dayixia.ai.skill.api.model.SkillUseMeta;

/**
 * 技能正文加载结果。
 *
 * @param rendered 渲染后的技能正文
 * @param usage    技能版本使用元信息
 */
public record SkillLoadResult(String rendered, SkillUseMeta usage) {
}

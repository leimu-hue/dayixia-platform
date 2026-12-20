package com.dayixia.ai.workspace.api.model;

import com.dayixia.ai.skill.api.model.SkillUseMeta;

/**
 * 技能资源读取结果。
 *
 * @param content 资源文本
 * @param usage   技能版本使用元信息
 */
public record SkillResourceResult(String content, SkillUseMeta usage) {
}

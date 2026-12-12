package com.dayixia.ai.skill.api.model;

import java.util.List;

/**
 * 重新同步结果：只返回同步语义字段，不复用导入结果结构。
 *
 * @param skill    同步后的技能摘要
 * @param changed  内容是否变化；摘要相同为 false
 * @param warnings 解析警告清单
 */
public record SkillResyncResultVO(SkillVO skill, boolean changed, List<SkillImportWarningVO> warnings) {
}

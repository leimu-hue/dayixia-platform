package com.dayixia.ai.skill.api;

/**
 * 技能引用计数：由智能体模块实现，供技能模块停用 / 删除前检查。
 *
 * <p>引用方统一为「未删除智能体」，包含停用智能体。
 */
public interface SkillReferenceChecker {

    /**
     * 统计挂载该技能的未删除智能体数。
     *
     * @param skillId 技能 ID
     * @return 去重后的智能体数
     */
    long countBySkillId(Long skillId);
}

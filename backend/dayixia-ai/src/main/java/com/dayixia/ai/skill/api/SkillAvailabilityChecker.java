package com.dayixia.ai.skill.api;

import com.dayixia.ai.skill.api.model.SkillAvailability;

import java.util.Collection;
import java.util.Map;

/**
 * 技能可用性查询与引用锁：供智能体校验挂载技能。
 *
 * <p>实现类在技能模块；智能体模块只依赖本接口，不直接访问技能表。
 */
public interface SkillAvailabilityChecker {

    /**
     * 批量查询未删除技能的可用性。
     *
     * @param skillIds 技能 ID 集合
     * @return 技能 ID 到可用性的映射；不存在或已删除的 ID 不在结果中
     */
    Map<Long, SkillAvailability> checkByIds(Collection<Long> skillIds);

    /**
     * 按 ID 升序锁定技能行，固定锁顺序避免死锁。
     *
     * @param skillIds 技能 ID 集合
     */
    void lockForReference(Collection<Long> skillIds);
}

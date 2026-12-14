package com.dayixia.ai.skill.api.model;

/**
 * 技能可用性快照：供智能体校验挂载技能与运行时过滤失效技能。
 *
 * @param id      技能 ID
 * @param name    技能名称
 * @param enabled 是否启用
 */
public record SkillAvailability(Long id, String name, boolean enabled) {

    /**
     * 未删除且已启用时才算可用。
     *
     * @return 可用时为 true
     */
    public boolean available() {
        return enabled;
    }
}

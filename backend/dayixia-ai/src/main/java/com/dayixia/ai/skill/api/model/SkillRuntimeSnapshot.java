package com.dayixia.ai.skill.api.model;

import com.dayixia.common.enums.EnabledStatus;

/**
 * 技能运行时读取的状态快照。
 *
 * @param id               技能 ID
 * @param name             技能名称
 * @param status           启用状态
 * @param deleted          是否已删除
 * @param currentVersionId 当前已发布版本 ID
 * @param description      技能描述
 */
public record SkillRuntimeSnapshot(
        Long id,
        String name,
        EnabledStatus status,
        boolean deleted,
        Long currentVersionId,
        String description) {
}

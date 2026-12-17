package com.dayixia.ai.skill.api.event;

import java.util.List;

/**
 * 技能历史版本清理后的领域事件。
 *
 * @param skillId    所属技能 ID
 * @param versionIds 已清理的版本 ID
 */
public record SkillVersionsExpiredEvent(Long skillId, List<Long> versionIds) {
    public SkillVersionsExpiredEvent {
        versionIds = List.copyOf(versionIds);
    }
}

package com.dayixia.ai.skill.api;

import java.util.Collection;
import java.util.Map;
import java.util.Set;

/**
 * 会话领域查询技能版本固定关系的只读契约。
 */
public interface SkillPinQuery {

    /**
     * 查询仍被活跃会话固定的技能版本 ID。
     *
     * @param versionIds 技能版本 ID
     * @return 被固定的技能版本 ID
     */
    Set<Long> findActivePinnedVersionIds(Collection<Long> versionIds);

    /**
     * 统计各技能版本被活跃会话固定的数量。
     *
     * @param versionIds 技能版本 ID
     * @return 技能版本 ID 与固定会话数量的映射
     */
    Map<Long, Long> countActivePinnedSessionsByVersions(Collection<Long> versionIds);
}

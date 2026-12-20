package com.dayixia.ai.skill.api;

import com.dayixia.ai.skill.api.model.SkillPublishedSummary;
import com.dayixia.ai.skill.api.model.SkillRuntimeSnapshot;
import com.dayixia.ai.skill.api.model.SkillVersionDefinition;
import com.dayixia.ai.skill.api.model.SkillVersionIdentity;

import java.util.Collection;
import java.util.List;

/**
 * 面向运行时与会话领域的已发布技能只读查询契约。
 */
public interface SkillVersionQuery {

    /**
     * 查询技能运行时快照，包含已删除的记录。
     *
     * @param skillId 技能 ID
     * @return 技能快照；技能不存在时返回 null
     */
    SkillRuntimeSnapshot findSkillRaw(Long skillId);

    /**
     * 按技能名称查询未删除技能的运行时快照。
     *
     * @param name 技能名称
     * @return 技能快照；技能不存在或已删除时返回 null
     */
    SkillRuntimeSnapshot findSkillRawByName(String name);

    /**
     * 锁定技能当前已发布版本，用于会话冻结。
     *
     * @param skillId 技能 ID
     * @return 技能快照；技能不存在时返回 null
     */
    SkillRuntimeSnapshot lockCurrentPublishedForFreeze(Long skillId);

    /**
     * 按技能名称查询启用且已发布的技能摘要。
     *
     * @param names 技能名称
     * @return 已发布技能摘要
     */
    List<SkillPublishedSummary> listEnabledPublishedByNames(Collection<String> names);

    /**
     * 查询技能版本的修订信息。
     *
     * @param versionId 技能版本 ID
     * @return 版本标识；版本不存在时返回 null
     */
    SkillVersionIdentity findVersionRevision(Long versionId);

    /**
     * 查询已发布技能版本的完整定义。
     *
     * @param versionId 技能版本 ID
     * @return 技能版本定义
     */
    SkillVersionDefinition loadVersionDefinition(Long versionId);

    /**
     * 读取已发布版本中的资源文本。
     *
     * @param versionId 技能版本 ID
     * @param path      资源相对路径
     * @return 资源文本
     */
    String readVersionResource(Long versionId, String path);

    /**
     * 查询技能版本包摘要。
     *
     * @param versionId 技能版本 ID
     * @return 包摘要；版本不存在返回空串
     */
    String findVersionDigest(Long versionId);
}

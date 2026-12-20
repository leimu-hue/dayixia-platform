package com.dayixia.ai.skill.api.model;

/**
 * 单次技能工具调用成功后的版本元信息。
 *
 * @param skillId   技能 ID
 * @param skillName 技能名称
 * @param versionId 技能版本 ID
 * @param revision  版本修订号
 * @param digest    版本包摘要
 * @param path      资源路径；技能正文加载为空串
 */
public record SkillUseMeta(
        Long skillId,
        String skillName,
        Long versionId,
        Integer revision,
        String digest,
        String path) {
}

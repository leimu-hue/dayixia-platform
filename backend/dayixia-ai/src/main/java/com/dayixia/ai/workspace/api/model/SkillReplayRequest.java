package com.dayixia.ai.workspace.api.model;

/**
 * 历史回放技能结果重读请求。
 *
 * @param skillId   技能 ID
 * @param skillName 技能名称
 * @param versionId 冻结版本 ID
 * @param revision  冻结版本修订号
 * @param digest    冻结版本包摘要
 * @param path      资源相对路径；加载技能正文为空串
 */
public record SkillReplayRequest(
        Long skillId,
        String skillName,
        Long versionId,
        Integer revision,
        String digest,
        String path) {
}

package com.dayixia.ai.workspace.api.model;

/**
 * 会话技能失效通知数据。
 *
 * @param sessionId 会话 ID
 * @param skillId   技能 ID
 * @param skillName 技能名称
 * @param versionId 冻结版本 ID
 * @param revision  冻结版本修订号
 * @param reason    失效原因代码
 */
public record SkillInvalidationNotice(
        Long sessionId,
        Long skillId,
        String skillName,
        Long versionId,
        Integer revision,
        String reason) {
}

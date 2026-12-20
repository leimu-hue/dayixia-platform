package com.dayixia.ai.workspace.api.event;

/**
 * 会话技能冻结失效领域事件；仅在条件更新成功后发布。
 *
 * @param sessionId 会话 ID
 * @param skillId   技能 ID
 * @param skillName 技能名称
 * @param versionId 冻结版本 ID
 * @param revision  冻结版本修订号
 * @param reason    失效原因代码
 */
public record SkillInvalidatedEvent(
        Long sessionId,
        Long skillId,
        String skillName,
        Long versionId,
        Integer revision,
        String reason) {
}

package com.dayixia.ai.skill.api.model;

import java.util.List;

/**
 * 单项提交结果。
 *
 * @param candidateId  候选标识
 * @param path         技能根路径
 * @param name         技能名称；解析失败时为空串
 * @param status       {@code CREATED} / {@code UPDATED} / {@code UNCHANGED} / {@code CONFLICT} / {@code FAILED}
 * @param skill        成功时的技能摘要；失败时为 null
 * @param errorCode    失败码；成功时为 0
 * @param errorMessage 失败原因（国际化文案）
 * @param warnings     该技能解析警告
 */
public record SkillBatchItemResultVO(
        String candidateId,
        String path,
        String name,
        String status,
        SkillVO skill,
        Integer errorCode,
        String errorMessage,
        List<SkillImportWarningVO> warnings) {
}

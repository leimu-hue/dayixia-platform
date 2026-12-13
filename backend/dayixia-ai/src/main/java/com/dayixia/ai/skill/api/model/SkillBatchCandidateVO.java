package com.dayixia.ai.skill.api.model;

/**
 * 暂存批次的候选技能。
 *
 * @param candidateId   本批次候选标识，提交时使用
 * @param path          技能根相对路径；根级技能为空串
 * @param name          说明文件中的技能名称；解析失败时为空串
 * @param fileCount     该技能目录下允许导入的文件数
 * @param status        {@code READY} / {@code INVALID}
 * @param message       状态技术说明
 * @param lastResult    最近一次提交结果：空串（未提交）/ {@code CREATED} / {@code UPDATED} /
 *                      {@code UNCHANGED} / {@code CONFLICT} / {@code FAILED}
 * @param lastErrorCode 最近一次提交失败码；未提交或成功为 0，文案由前端按码映射
 */
public record SkillBatchCandidateVO(
        String candidateId,
        String path,
        String name,
        Integer fileCount,
        String status,
        String message,
        String lastResult,
        Integer lastErrorCode) {
}

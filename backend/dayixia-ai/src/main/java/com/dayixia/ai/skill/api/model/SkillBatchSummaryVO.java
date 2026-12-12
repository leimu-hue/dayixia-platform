package com.dayixia.ai.skill.api.model;

/**
 * 可继续的暂存批次摘要（「继续上次准备」卡片）。
 *
 * <p>服务端只返回来源字段，不拼接展示文案：上传展示 {@code sourceFileName}，GITHUB 展示
 * {@code sourceUrl} + {@code sourceRef} + {@code scanRoot}，URL 直链只展示 {@code sourceUrl}。
 *
 * @param batchId        批次标识
 * @param status         {@code SELECTABLE} / {@code PARTIAL}
 * @param sourceType     {@code UPLOAD} / {@code GITHUB} / {@code URL}
 * @param sourceFileName 上传来源原始文件名；远程批次为空串
 * @param sourceUrl      归一化来源地址；上传为空串
 * @param sourceRef      版本标识；上传与 URL 直链为空串
 * @param scanRoot       批次级扫描根；URL 直链卡片不展示
 * @param candidateTotal 本批次候选技能总数
 * @param expiresAt      有效期截止时间（ISO 8601）
 * @param updateTime     最近一次操作时间（ISO 8601）
 */
public record SkillBatchSummaryVO(
        String batchId,
        String status,
        String sourceType,
        String sourceFileName,
        String sourceUrl,
        String sourceRef,
        String scanRoot,
        Integer candidateTotal,
        String expiresAt,
        String updateTime) {
}

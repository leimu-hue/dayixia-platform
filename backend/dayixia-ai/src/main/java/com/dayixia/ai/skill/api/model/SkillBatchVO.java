package com.dayixia.ai.skill.api.model;

import java.util.List;

/**
 * 暂存批次出参：准备结果与批次查询共用。
 *
 * @param batchId        批次标识，后续查询与提交使用
 * @param status         批次状态，取值见批次状态机
 * @param sourceType     {@code UPLOAD} / {@code GITHUB} / {@code URL}
 * @param sourceFileName 上传来源原始文件名（不含路径）；远程批次为空串
 * @param sourceUrl      归一化来源地址；上传为空串
 * @param sourceRef      实际版本标识；上传与 URL 直链为空串
 * @param scanRoot       批次级扫描根；空串表示从来源根扫描，与技能级来源路径不是同一层级
 * @param expiresAt      有效期截止时间（ISO 8601）
 * @param candidates     本页候选技能清单
 * @param candidateTotal 本批次候选技能总数
 * @param candidatePage  当前候选页码，从 1 起
 * @param hiddenCount    本页未列出的候选数量，可通过批次查询分页取回
 * @param warnings       解析警告清单
 */
public record SkillBatchVO(
        String batchId,
        String status,
        String sourceType,
        String sourceFileName,
        String sourceUrl,
        String sourceRef,
        String scanRoot,
        String expiresAt,
        List<SkillBatchCandidateVO> candidates,
        Integer candidateTotal,
        Integer candidatePage,
        Integer hiddenCount,
        List<SkillImportWarningVO> warnings) {
}

package com.dayixia.ai.skill.api.model;

import java.util.List;

/**
 * 批量提交结果：逐项独立判定，不因一项失败回滚整批。
 *
 * @param batchId     批次标识
 * @param batchStatus {@code COMMITTED}（全部成功，不可再次提交）/ {@code PARTIAL}（存在失败项，可在有效期内重试）
 * @param total       去重后的提交项数量
 * @param succeeded   成功写入项数量（含新建、覆盖、无变化）
 * @param failed      失败项数量（含同名冲突）
 * @param items       逐项结果
 */
public record SkillBatchCommitResultVO(
        String batchId,
        String batchStatus,
        Integer total,
        Integer succeeded,
        Integer failed,
        List<SkillBatchItemResultVO> items) {
}

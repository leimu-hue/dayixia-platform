package com.dayixia.ai.skill.api.model;

import java.util.List;

/**
 * 可继续批次清单，空数组表示没有未结束的准备结果。
 *
 * @param batches 可继续批次，最多一条
 */
public record SkillBatchListVO(List<SkillBatchSummaryVO> batches) {
}

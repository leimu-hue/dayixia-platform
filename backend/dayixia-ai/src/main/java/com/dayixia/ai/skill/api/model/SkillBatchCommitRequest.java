package com.dayixia.ai.skill.api.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/**
 * 批量提交入参。
 *
 * @param candidateIds 勾选项标识，必须全部属于该批次候选索引
 * @param overwrite    是否覆盖同名技能，缺省 {@code false}；作用于整批，冲突按每项独立判定
 */
public record SkillBatchCommitRequest(
        @NotEmpty List<@NotBlank String> candidateIds,
        Boolean overwrite) {
}

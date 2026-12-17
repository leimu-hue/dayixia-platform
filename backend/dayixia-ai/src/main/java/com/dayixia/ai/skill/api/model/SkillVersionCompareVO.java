package com.dayixia.ai.skill.api.model;

import java.util.List;

/**
 * 两个技能版本之间的差异。
 *
 * @param base            基准版本
 * @param target          目标版本
 * @param entryChanged    入口正文是否变化
 * @param entryDiff       入口正文差异文本
 * @param diffTruncated   差异文本是否被截断
 * @param resourceChanges 资源文件差异
 */
public record SkillVersionCompareVO(
        SkillVersionSummaryVO base,
        SkillVersionSummaryVO target,
        boolean entryChanged,
        String entryDiff,
        boolean diffTruncated,
        List<SkillVersionResourceChangeVO> resourceChanges) {
}

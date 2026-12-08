package com.dayixia.ai.skill.api.model;

/**
 * 技能摘要出参（列表与导入结果共用）。
 *
 * <p>只含元数据与统计值，不含正文与资源内容；状态与来源按 API 文档返回基本类型。
 */
public record SkillVO(
        Long id,
        String name,
        String description,
        String whenToUse,
        Integer status,
        Integer sort,
        String sourceType,
        String sourceUrl,
        Integer fileCount,
        Integer totalSize,
        Integer revision,
        String createTime,
        String updateTime) {
}

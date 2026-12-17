package com.dayixia.ai.skill.api.model;

import java.util.List;
import java.util.Map;

/**
 * 技能详情出参。
 *
 * <p>正文从技能文件存储按索引读取后传入；资源只返回路径、大小与摘要，不返回内容。
 */
public record SkillDetailVO(
        Long id,
        String name,
        String description,
        String whenToUse,
        String content,
        Map<String, Object> metadata,
        Integer status,
        Integer sort,
        String sourceType,
        String sourceUrl,
        String sourceRef,
        String sourcePath,
        String packageDigest,
        Integer fileCount,
        Integer totalSize,
        Integer revision,
        Long currentVersionId,
        Long editVersionId,
        List<SkillFileVO> files,
        String createTime,
        String updateTime) {
}

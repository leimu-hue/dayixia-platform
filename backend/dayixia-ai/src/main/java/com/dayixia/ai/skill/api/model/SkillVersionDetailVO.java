package com.dayixia.ai.skill.api.model;

import java.util.List;
import java.util.Map;

/**
 * 技能版本详情出参。
 *
 * @param id                 版本 ID
 * @param skillId            技能 ID
 * @param name               技能名称
 * @param revision           修订号
 * @param status             发布状态
 * @param current            是否为当前版本
 * @param description        技能描述
 * @param whenToUse          使用提示
 * @param metadata           frontmatter 元数据
 * @param entryContent       入口文件正文
 * @param entrySize          入口文件字节数
 * @param entrySha256        入口文件摘要
 * @param fileCount          资源文件数
 * @param totalSize          文件总字节数
 * @param packageDigest      技能包摘要
 * @param sourceType         来源类型
 * @param sourceUrl          来源地址
 * @param sourceRef          来源分支、标签或提交
 * @param sourcePath         来源仓库内路径
 * @param files              资源文件索引
 * @param activeSessionCount 固定该版本的活跃会话数
 * @param baseVersionId      基础版本 ID
 * @param baseRevision       基础版本修订号
 * @param publishNote        发布说明
 * @param publishedTime      发布时间
 * @param createTime         创建时间
 */
public record SkillVersionDetailVO(
        Long id,
        Long skillId,
        String name,
        Integer revision,
        String status,
        boolean current,
        String description,
        String whenToUse,
        Map<String, Object> metadata,
        String entryContent,
        Integer entrySize,
        String entrySha256,
        Integer fileCount,
        Integer totalSize,
        String packageDigest,
        String sourceType,
        String sourceUrl,
        String sourceRef,
        String sourcePath,
        List<SkillVersionFileVO> files,
        Long activeSessionCount,
        Long baseVersionId,
        Integer baseRevision,
        String publishNote,
        String publishedTime,
        String createTime) {
}

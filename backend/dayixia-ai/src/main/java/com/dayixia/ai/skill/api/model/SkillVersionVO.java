package com.dayixia.ai.skill.api.model;

/**
 * 技能版本列表项出参。
 *
 * @param id                 版本 ID
 * @param revision           修订号
 * @param status             发布状态
 * @param current            是否为当前版本
 * @param description        技能描述
 * @param entrySize          入口文件字节数
 * @param fileCount          资源文件数
 * @param totalSize          文件总字节数
 * @param activeSessionCount 固定该版本的活跃会话数
 * @param baseVersionId      基础版本 ID
 * @param baseRevision       基础版本修订号
 * @param publishNote        发布说明
 * @param publishedTime      发布时间
 * @param createTime         创建时间
 */
public record SkillVersionVO(
        Long id,
        Integer revision,
        String status,
        boolean current,
        String description,
        Integer entrySize,
        Integer fileCount,
        Integer totalSize,
        Long activeSessionCount,
        Long baseVersionId,
        Integer baseRevision,
        String publishNote,
        String publishedTime,
        String createTime) {
}

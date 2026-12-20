package com.dayixia.ai.workspace.api.model;

/**
 * 用户项目分页摘要。
 *
 * @param id           项目 ID
 * @param name         项目名称
 * @param description  项目描述
 * @param initStatus   初始内容状态代码
 * @param initSource   初始内容来源代码
 * @param sessionCount 会话数量
 * @param createTime   创建时间，yyyy-MM-dd HH:mm:ss
 * @param updateTime   更新时间，yyyy-MM-dd HH:mm:ss
 */
public record ProjectSummary(
        Long id,
        String name,
        String description,
        String initStatus,
        String initSource,
        int sessionCount,
        String createTime,
        String updateTime) {
}

package com.dayixia.ai.workspace.api.model;

/**
 * 管理端项目分页行。
 *
 * @param id           项目 ID
 * @param name         项目名称
 * @param ownerUserId  属主用户 ID
 * @param initStatus   初始内容状态代码
 * @param sessionCount 会话数量
 * @param createTime   创建时间，yyyy-MM-dd HH:mm:ss
 * @param updateTime   更新时间，yyyy-MM-dd HH:mm:ss
 */
public record AdminProjectRow(
        Long id,
        String name,
        Long ownerUserId,
        String initStatus,
        int sessionCount,
        String createTime,
        String updateTime) {
}

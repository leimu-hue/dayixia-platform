package com.dayixia.server.admin.model;

/**
 * 管理端项目摘要出参。
 *
 * @param id            项目 ID
 * @param name          项目名称
 * @param ownerUserId   属主用户 ID
 * @param ownerUsername 属主用户名
 * @param initStatus    初始内容状态代码
 * @param sessionCount  会话数量
 * @param createTime    创建时间
 * @param updateTime    更新时间
 */
public record AdminProjectVO(Long id, String name, Long ownerUserId, String ownerUsername,
                             String initStatus, int sessionCount, String createTime, String updateTime) {
}

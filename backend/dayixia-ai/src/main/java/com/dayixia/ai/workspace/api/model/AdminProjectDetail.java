package com.dayixia.ai.workspace.api.model;

import java.util.List;

/**
 * 管理端项目详情：只含项目元数据与属主 ID、会话列表。
 *
 * @param id           项目 ID
 * @param name         项目名称
 * @param description  项目描述
 * @param initSource   初始内容来源代码
 * @param initStatus   初始内容状态代码
 * @param sessionCount 会话数量
 * @param ownerUserId  属主用户 ID
 * @param createTime   创建时间，yyyy-MM-dd HH:mm:ss
 * @param updateTime   更新时间，yyyy-MM-dd HH:mm:ss
 * @param sessions     会话出参列表
 */
public record AdminProjectDetail(
        Long id,
        String name,
        String description,
        String initSource,
        String initStatus,
        int sessionCount,
        Long ownerUserId,
        String createTime,
        String updateTime,
        List<SessionVO> sessions) {
}

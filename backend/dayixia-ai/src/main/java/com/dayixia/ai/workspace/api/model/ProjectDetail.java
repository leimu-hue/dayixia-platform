package com.dayixia.ai.workspace.api.model;

/**
 * 用户项目详情。
 *
 * @param id              项目 ID
 * @param name            项目名称
 * @param description     项目描述
 * @param initSource      初始内容来源代码
 * @param initStatus      初始内容状态代码
 * @param sessionCount    会话数量
 * @param activeSessionId 当前进行中会话 ID；无则 null
 * @param initErrorCode   导入失败错误码；无失败为 0
 * @param initError       已本地化的导入失败文案；无失败为空串
 * @param createTime      创建时间，yyyy-MM-dd HH:mm:ss
 * @param updateTime      更新时间，yyyy-MM-dd HH:mm:ss
 */
public record ProjectDetail(
        Long id,
        String name,
        String description,
        String initSource,
        String initStatus,
        int sessionCount,
        Long activeSessionId,
        int initErrorCode,
        String initError,
        String createTime,
        String updateTime) {
}

package com.dayixia.server.admin.model;

import com.dayixia.ai.workspace.api.model.SessionVO;

import java.util.List;

/**
 * 管理端项目详情出参。
 *
 * @param id           项目 ID
 * @param name         项目名称
 * @param description  项目描述
 * @param initSource   初始内容来源代码
 * @param initStatus   初始内容状态代码
 * @param sessionCount 会话数量
 * @param createTime   创建时间
 * @param updateTime   更新时间
 * @param owner        属主信息
 * @param sessions     会话列表
 */
public record AdminProjectDetailVO(Long id, String name, String description, String initSource,
                                   String initStatus, int sessionCount, String createTime, String updateTime,
                                   OwnerVO owner, List<SessionVO> sessions) {
}

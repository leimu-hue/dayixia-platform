package com.dayixia.ai.workspace.api.model;

/**
 * 创建空白项目命令。
 *
 * @param name             项目名称；去空白后为空使用默认名称
 * @param description      项目描述
 * @param channelAccountId 入口渠道账号 ID
 */
public record ProjectCreateCommand(String name, String description, Long channelAccountId) {
}

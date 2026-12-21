package com.dayixia.ai.workspace.api.model;

/**
 * 创建空白项目请求体。
 *
 * @param name             项目名称
 * @param description      项目描述
 * @param channelAccountId 入口渠道账号 ID，必填
 */
public record ProjectCreateRequest(String name, String description, Long channelAccountId) {
}

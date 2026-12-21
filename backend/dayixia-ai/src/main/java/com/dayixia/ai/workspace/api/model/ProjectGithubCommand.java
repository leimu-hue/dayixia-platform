package com.dayixia.ai.workspace.api.model;

/**
 * GitHub 公开仓库创建项目命令。
 *
 * @param url              GitHub 公开仓库链接
 * @param name             项目名称
 * @param description      项目描述
 * @param channelAccountId 入口渠道账号 ID
 */
public record ProjectGithubCommand(String url, String name, String description, Long channelAccountId) {
}

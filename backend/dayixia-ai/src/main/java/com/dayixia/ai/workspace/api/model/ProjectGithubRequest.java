package com.dayixia.ai.workspace.api.model;

/**
 * GitHub 仓库创建项目请求体。
 *
 * @param url         GitHub 公开仓库链接
 * @param name        项目名称
 * @param description 项目描述
 */
public record ProjectGithubRequest(String url, String name, String description) {
}

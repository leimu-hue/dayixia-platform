package com.dayixia.ai.workspace.api.model;

/**
 * 创建空白项目请求体。
 *
 * @param name        项目名称
 * @param description 项目描述
 */
public record ProjectCreateRequest(String name, String description) {
}

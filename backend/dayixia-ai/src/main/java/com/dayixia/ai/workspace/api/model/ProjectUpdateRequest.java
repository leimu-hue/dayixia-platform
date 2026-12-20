package com.dayixia.ai.workspace.api.model;

/**
 * 修改项目请求体。
 *
 * @param name        项目名称
 * @param description 项目描述
 */
public record ProjectUpdateRequest(String name, String description) {
}

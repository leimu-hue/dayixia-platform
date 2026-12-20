package com.dayixia.ai.workspace.api.model;

/**
 * 修改项目名称与描述命令。
 *
 * @param name        项目名称，必填
 * @param description 项目描述；null 表示保持原值，空串表示清空
 */
public record ProjectUpdateCommand(String name, String description) {
}

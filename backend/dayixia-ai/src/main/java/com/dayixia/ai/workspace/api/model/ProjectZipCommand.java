package com.dayixia.ai.workspace.api.model;

/**
 * 上传 zip 创建项目命令（上传流由服务方法单独传入）。
 *
 * @param name        项目名称
 * @param description 项目描述
 */
public record ProjectZipCommand(String name, String description) {
}

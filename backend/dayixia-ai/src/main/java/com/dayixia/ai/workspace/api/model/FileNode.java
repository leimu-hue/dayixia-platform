package com.dayixia.ai.workspace.api.model;

/**
 * 项目文件树节点（直接子项）。
 *
 * @param name       文件名或目录名
 * @param path       相对项目根的路径，统一使用 {@code /} 分隔
 * @param type       节点类型：DIR / FILE
 * @param size       文件字节数；目录为 0
 * @param modifiedAt 修改时间，yyyy-MM-dd HH:mm:ss
 */
public record FileNode(
        String name,
        String path,
        String type,
        long size,
        String modifiedAt) {
}

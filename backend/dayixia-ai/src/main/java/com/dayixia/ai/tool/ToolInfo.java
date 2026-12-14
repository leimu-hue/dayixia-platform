package com.dayixia.ai.tool;

/**
 * 工具目录中的单个工具条目。
 *
 * @param name            工具名（{@code @Tool#name}）
 * @param description     工具说明（构建时为注解兜底文案，{@link ToolRegistry#listGroups()} 按请求语言解析）
 * @param requiresSandbox 是否需要沙箱
 */
public record ToolInfo(String name, String description, boolean requiresSandbox) {
}

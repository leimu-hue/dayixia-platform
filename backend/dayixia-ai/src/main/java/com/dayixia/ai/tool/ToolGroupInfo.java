package com.dayixia.ai.tool;

import java.util.List;

/**
 * 工具目录中的一个工具组。
 *
 * @param group           组键
 * @param description     组说明（构建时为兜底文案，{@link ToolRegistry#listGroups()} 按请求语言解析）
 * @param requiresSandbox 组内工具是否需要沙箱
 * @param tools           组内工具，按名称升序
 */
public record ToolGroupInfo(String group, String description, boolean requiresSandbox, List<ToolInfo> tools) {
}

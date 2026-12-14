package com.dayixia.ai.agent.api.model;

import java.util.List;

/**
 * 工具目录分组。
 *
 * @param group           组键
 * @param description     组说明
 * @param requiresSandbox 组内工具是否需要沙箱
 * @param tools           组内工具
 */
public record AgentToolGroupVO(
        String group,
        String description,
        boolean requiresSandbox,
        List<AgentToolVO> tools) {
}

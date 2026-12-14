package com.dayixia.ai.agent.api.model;

/**
 * 工具目录条目。
 *
 * @param name            工具名（{@code @Tool#name}）
 * @param description     工具说明
 * @param requiresSandbox 是否需要沙箱
 */
public record AgentToolVO(String name, String description, boolean requiresSandbox) {
}

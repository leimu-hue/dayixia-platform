package com.dayixia.ai.agent.api.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * 启用 / 停用智能体入参。
 *
 * @param status 状态库值：0-停用，1-启用
 */
public record AgentStatusRequest(@NotNull @Min(0) @Max(1) Integer status) {
}

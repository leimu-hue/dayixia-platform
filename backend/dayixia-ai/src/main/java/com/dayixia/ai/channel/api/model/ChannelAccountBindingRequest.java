package com.dayixia.ai.channel.api.model;

import jakarta.validation.constraints.NotNull;

/**
 * 渠道账号绑定智能体入参。
 *
 * <p>{@code bound=true} 表示绑定 / 改绑，必须提供 {@code agentId}；
 * {@code bound=false} 表示解绑，忽略 {@code agentId}。
 *
 * @param agentId 目标智能体 ID
 * @param bound   是否绑定
 */
public record ChannelAccountBindingRequest(
        Long agentId,
        @NotNull Boolean bound) {
}

package com.dayixia.ai.channel.api.model;

import jakarta.validation.constraints.NotNull;

/**
 * 渠道账号启停入参。
 *
 * @param status 目标状态：0-停用，1-启用
 */
public record ChannelAccountStatusRequest(
        @NotNull Integer status) {
}

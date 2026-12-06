package com.dayixia.ai.modelconfig.api.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * 通道启停入参。
 */
public record ChannelStatusRequest(
        @NotNull @Min(0) @Max(1) Integer status) {
}

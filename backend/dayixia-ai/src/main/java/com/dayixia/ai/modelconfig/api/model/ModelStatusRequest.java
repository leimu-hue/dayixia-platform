package com.dayixia.ai.modelconfig.api.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * 模型启停入参。
 */
public record ModelStatusRequest(
        @NotNull @Min(0) @Max(1) Integer status) {
}

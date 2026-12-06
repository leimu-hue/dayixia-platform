package com.dayixia.ai.modelconfig.api.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import com.dayixia.ai.modelconfig.api.enums.Modality;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 新增模型入参。
 *
 * <p>输入与输出模态均不可为空；温度与最大输出长度只对输出含文本的模型生效。
 */
public record ModelCreateRequest(
        @NotNull Long channelId,
        @NotBlank @Size(max = 64) @Pattern(regexp = "[A-Za-z0-9._:/@-]+") String modelKey,
        @NotBlank @Size(max = 64) String displayName,
        @NotEmpty List<@NotNull Modality> inputModalities,
        @NotEmpty List<@NotNull Modality> outputModalities,
        @DecimalMin("0.00") @DecimalMax("2.00") @Digits(integer = 1, fraction = 2) BigDecimal temperature,
        @Min(0) @Max(131072) Integer maxTokens,
        Map<String, Object> extParams,
        @Min(0) @Max(9999) Integer sort) {
}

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
 * 编辑模型入参。
 *
 * <p>所属通道创建后不可变更，故不含 channelId；扩展参数为 null 表示不修改，空对象表示清空。
 */
public record ModelUpdateRequest(
        @NotBlank @Size(max = 64) @Pattern(regexp = "[A-Za-z0-9._:/@-]+") String modelKey,
        @NotBlank @Size(max = 64) String displayName,
        @NotEmpty List<@NotNull Modality> inputModalities,
        @NotEmpty List<@NotNull Modality> outputModalities,
        @DecimalMin("0.00") @DecimalMax("2.00") @Digits(integer = 1, fraction = 2) BigDecimal temperature,
        @Min(0) @Max(131072) Integer maxTokens,
        Map<String, Object> extParams,
        @Min(0) @Max(9999) Integer sort) {
}

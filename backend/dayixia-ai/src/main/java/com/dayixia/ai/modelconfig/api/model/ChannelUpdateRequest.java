package com.dayixia.ai.modelconfig.api.model;

import java.util.Map;

import com.dayixia.ai.modelconfig.api.enums.ModelProtocol;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 编辑接入通道入参。
 *
 * <p>密钥为空或省略表示保持原密钥不变；扩展参数为 null 表示不修改，空对象表示清空。
 */
public record ChannelUpdateRequest(
        @NotBlank @Size(max = 32) String brand,
        @NotBlank @Size(max = 64) String name,
        @NotNull ModelProtocol protocol,
        @NotBlank @Size(max = 255) @Pattern(regexp = "^\\s*https?://\\S+\\s*$") String baseUrl,
        @Size(max = 256) String apiKey,
        Map<String, Object> extParams,
        @Min(0) @Max(9999) Integer sort) {
}

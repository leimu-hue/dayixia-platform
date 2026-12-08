package com.dayixia.ai.modelconfig.api.model;

import com.dayixia.ai.modelconfig.api.enums.ModelProtocol;
import jakarta.validation.constraints.*;

import java.util.Map;

/**
 * 新增接入通道入参。
 *
 * <p>密钥必填；Base URL 允许首尾空白，服务层保存前统一去空白与末尾斜杠。
 */
public record ChannelCreateRequest(
        @NotBlank @Size(max = 32) String brand,
        @NotBlank @Size(max = 64) String name,
        @NotNull ModelProtocol protocol,
        @NotBlank @Size(max = 255) @Pattern(regexp = "^\\s*https?://\\S+\\s*$") String baseUrl,
        @NotBlank @Size(max = 256) String apiKey,
        Map<String, Object> extParams,
        @Min(0) @Max(9999) Integer sort) {
}

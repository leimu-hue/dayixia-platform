package com.dayixia.ai.channel.api.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Map;

/**
 * 新建渠道账号入参。
 *
 * <p>凭证字段由渠道类型描述符声明；账号标识创建后不可修改。
 *
 * @param channelType 渠道类型
 * @param accountKey  账号标识
 * @param displayName 展示名；为空回落账号标识
 * @param credential  凭证键值；必填类型必须提供
 * @param extParams   扩展参数，默认空对象
 * @param sort        排序值 0–9999，默认 0
 */
public record ChannelAccountCreateRequest(
        @NotBlank @Size(max = 32) String channelType,
        @NotBlank @Size(max = 128) String accountKey,
        @Size(max = 128) String displayName,
        Map<String, String> credential,
        Map<String, Object> extParams,
        @Min(0) @Max(9999) Integer sort) {
}

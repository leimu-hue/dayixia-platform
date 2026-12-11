package com.dayixia.ai.channel.api.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import java.util.Map;

/**
 * 编辑渠道账号入参。
 *
 * <p>渠道类型与账号标识不可修改；凭证省略或为 {@code null} 表示保持原凭证，
 * 扩展参数 {@code null} 表示不修改、空对象表示清空。
 *
 * @param displayName 展示名；不传保持原值
 * @param credential  凭证键值；null 保持原凭证
 * @param extParams   扩展参数；null 保持、空对象清空
 * @param sort        排序值 0–9999；不传保持原值
 */
public record ChannelAccountUpdateRequest(
        @Size(max = 128) String displayName,
        Map<String, String> credential,
        Map<String, Object> extParams,
        @Min(0) @Max(9999) Integer sort) {
}

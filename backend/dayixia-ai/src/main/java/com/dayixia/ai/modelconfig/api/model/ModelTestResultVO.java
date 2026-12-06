package com.dayixia.ai.modelconfig.api.model;

import com.dayixia.ai.modelconfig.api.enums.ConnectivityCategory;

/**
 * 连通性测试结果。
 *
 * <p>只用于即时反馈，不落库；detail 为截断并脱敏后的技术摘要。
 */
public record ModelTestResultVO(
        boolean success,
        ConnectivityCategory category,
        long latencyMs,
        String detail) {
}

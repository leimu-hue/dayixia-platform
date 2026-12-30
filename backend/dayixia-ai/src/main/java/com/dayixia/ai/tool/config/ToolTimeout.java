package com.dayixia.ai.tool.config;

import org.springframework.boot.context.properties.bind.Name;

import java.time.Duration;

/**
 * 单个工具的超时范围配置。
 *
 * @param defaultTimeout 缺省超时
 * @param min            允许的最小超时
 * @param max            允许的最大超时
 */
public record ToolTimeout(@Name("default") Duration defaultTimeout, Duration min, Duration max) {

    public ToolTimeout {
        if (defaultTimeout == null || min == null || max == null
                || defaultTimeout.isZero() || defaultTimeout.isNegative()
                || min.isZero() || min.isNegative()
                || max.isZero() || max.isNegative()) {
            throw new IllegalStateException("Tool timeout durations must be positive");
        }
        if (min.compareTo(defaultTimeout) > 0 || defaultTimeout.compareTo(max) > 0) {
            throw new IllegalStateException("Tool timeout must satisfy min <= default <= max");
        }
    }

    /**
     * 将请求的毫秒超时按该工具范围钳制。
     *
     * @param requestedMillis 请求毫秒，null 表示使用缺省值
     * @return 钳制后的超时
     */
    public Duration clampMillis(Long requestedMillis) {
        if (requestedMillis == null) {
            return defaultTimeout;
        }
        Duration requested = Duration.ofMillis(requestedMillis);
        if (requested.compareTo(min) < 0) {
            return min;
        }
        if (requested.compareTo(max) > 0) {
            return max;
        }
        return requested;
    }

    /**
     * 缺省超时毫秒数。
     *
     * @return 毫秒
     */
    public long defaultMillis() {
        return defaultTimeout.toMillis();
    }

    /**
     * 最小超时毫秒数。
     *
     * @return 毫秒
     */
    public long minMillis() {
        return min.toMillis();
    }

    /**
     * 最大超时毫秒数。
     *
     * @return 毫秒
     */
    public long maxMillis() {
        return max.toMillis();
    }
}

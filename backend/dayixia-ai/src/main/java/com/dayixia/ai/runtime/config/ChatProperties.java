package com.dayixia.ai.runtime.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 对话运行时配置（dayixia.ai.chat.*）。
 *
 * @param timeout            单轮对话总超时
 * @param staleAfter         生成中标志超时回收阈值，必须大于 timeout
 * @param maxContentBytes    用户消息正文 UTF-8 字节上限
 * @param titleMaxCodePoints 默认会话标题自动截取的码点上限
 * @param toolResultMaxBytes 工具结果统一截断与展示字节上限
 */
@ConfigurationProperties(prefix = "dayixia.ai.chat")
public record ChatProperties(
        Duration timeout,
        Duration staleAfter,
        Integer maxContentBytes,
        Integer titleMaxCodePoints,
        Integer toolResultMaxBytes) {

    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(120);
    private static final Duration DEFAULT_STALE_AFTER = Duration.ofMinutes(10);
    private static final int DEFAULT_MAX_CONTENT_BYTES = 32 * 1024;
    private static final int DEFAULT_TITLE_MAX_CODE_POINTS = 20;
    private static final int DEFAULT_TOOL_RESULT_MAX_BYTES = 16_384;

    public ChatProperties {
        timeout = timeout == null || timeout.isZero() || timeout.isNegative() ? DEFAULT_TIMEOUT : timeout;
        staleAfter = staleAfter == null || staleAfter.isZero() || staleAfter.isNegative()
                ? DEFAULT_STALE_AFTER : staleAfter;
        if (!staleAfter.minus(timeout).isPositive()) {
            throw new IllegalStateException("dayixia.ai.chat.stale-after must be greater than timeout");
        }
        maxContentBytes = maxContentBytes == null || maxContentBytes <= 0
                ? DEFAULT_MAX_CONTENT_BYTES : maxContentBytes;
        titleMaxCodePoints = titleMaxCodePoints == null || titleMaxCodePoints <= 0
                ? DEFAULT_TITLE_MAX_CODE_POINTS : titleMaxCodePoints;
        toolResultMaxBytes = toolResultMaxBytes == null || toolResultMaxBytes <= 0
                ? DEFAULT_TOOL_RESULT_MAX_BYTES : toolResultMaxBytes;
    }

    /**
     * 全默认配置，供测试与兼容构造使用。
     *
     * @return 默认配置
     */
    public static ChatProperties defaults() {
        return new ChatProperties(null, null, null, null, null);
    }
}

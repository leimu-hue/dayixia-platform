package com.dayixia.ai.runtime.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * 对话运行时配置（dayixia.ai.chat.*）。
 *
 * @param timeout                  单轮对话总超时
 * @param staleAfter               生成中标志超时回收阈值，必须大于 timeout
 * @param maxToolIterations        单轮工具循环最大轮数
 * @param maxContentBytes          用户消息正文 UTF-8 字节上限
 * @param titleMaxCodePoints       默认会话标题自动截取的码点上限
 * @param toolResultMaxBytes       工具结果回填模型与界面展示截断字节上限
 * @param toolResultStoreMaxBytes  工具结果落库单条字节上限
 * @param history                  历史窗口参数
 */
@ConfigurationProperties(prefix = "dayixia.ai.chat")
public record ChatProperties(
        Duration timeout,
        Duration staleAfter,
        Integer maxToolIterations,
        Integer maxContentBytes,
        Integer titleMaxCodePoints,
        Integer toolResultMaxBytes,
        Integer toolResultStoreMaxBytes,
        ChatHistoryProperties history) {

    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(120);
    private static final Duration DEFAULT_STALE_AFTER = Duration.ofMinutes(10);
    private static final int DEFAULT_MAX_TOOL_ITERATIONS = 8;
    private static final int DEFAULT_MAX_CONTENT_BYTES = 32 * 1024;
    private static final int DEFAULT_TITLE_MAX_CODE_POINTS = 20;
    private static final int DEFAULT_TOOL_RESULT_MAX_BYTES = 16_384;
    private static final int DEFAULT_TOOL_RESULT_STORE_MAX_BYTES = 65_536;
    private static final ChatHistoryProperties DEFAULT_HISTORY = new ChatHistoryProperties(null, null, null);

    public ChatProperties {
        timeout = timeout == null || timeout.isZero() || timeout.isNegative() ? DEFAULT_TIMEOUT : timeout;
        staleAfter = staleAfter == null || staleAfter.isZero() || staleAfter.isNegative()
                ? DEFAULT_STALE_AFTER : staleAfter;
        if (!staleAfter.minus(timeout).isPositive()) {
            throw new IllegalStateException("dayixia.ai.chat.stale-after must be greater than timeout");
        }
        maxToolIterations = maxToolIterations == null || maxToolIterations <= 0
                ? DEFAULT_MAX_TOOL_ITERATIONS : maxToolIterations;
        maxContentBytes = maxContentBytes == null || maxContentBytes <= 0
                ? DEFAULT_MAX_CONTENT_BYTES : maxContentBytes;
        titleMaxCodePoints = titleMaxCodePoints == null || titleMaxCodePoints <= 0
                ? DEFAULT_TITLE_MAX_CODE_POINTS : titleMaxCodePoints;
        toolResultMaxBytes = toolResultMaxBytes == null || toolResultMaxBytes <= 0
                ? DEFAULT_TOOL_RESULT_MAX_BYTES : toolResultMaxBytes;
        toolResultStoreMaxBytes = toolResultStoreMaxBytes == null || toolResultStoreMaxBytes <= 0
                ? DEFAULT_TOOL_RESULT_STORE_MAX_BYTES : toolResultStoreMaxBytes;
        if (toolResultStoreMaxBytes < toolResultMaxBytes) {
            toolResultStoreMaxBytes = toolResultMaxBytes;
        }
        history = history == null ? DEFAULT_HISTORY : history;
    }
}

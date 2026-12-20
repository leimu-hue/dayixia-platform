package com.dayixia.ai.runtime.config;

/**
 * 历史窗口配置。
 *
 * @param maxTurns       最大完整回合数
 * @param maxTokens      token 预算
 * @param charsPerToken  字符估算 token 的除数
 */
public record ChatHistoryProperties(Integer maxTurns, Integer maxTokens, Integer charsPerToken) {

    private static final int DEFAULT_MAX_TURNS = 20;
    private static final int DEFAULT_MAX_TOKENS = 24_000;
    private static final int DEFAULT_CHARS_PER_TOKEN = 2;

    public ChatHistoryProperties {
        maxTurns = maxTurns == null || maxTurns <= 0 ? DEFAULT_MAX_TURNS : maxTurns;
        maxTokens = maxTokens == null || maxTokens <= 0 ? DEFAULT_MAX_TOKENS : maxTokens;
        charsPerToken = charsPerToken == null || charsPerToken <= 0
                ? DEFAULT_CHARS_PER_TOKEN : charsPerToken;
    }
}

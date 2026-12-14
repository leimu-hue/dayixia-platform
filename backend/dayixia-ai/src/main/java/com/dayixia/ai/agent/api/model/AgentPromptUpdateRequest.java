package com.dayixia.ai.agent.api.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 保存智能体提示词入参。
 *
 * @param systemPrompt       系统提示词，UTF-8 不超过 16 KB
 * @param welcomeMessage     欢迎语，0–2048 字符
 * @param suggestedQuestions 推荐问题，最多 6 条，每条 0–200 字符
 */
public record AgentPromptUpdateRequest(
        @NotBlank String systemPrompt,
        @Size(max = 2048) String welcomeMessage,
        @Size(max = 6) List<@Size(max = 200) String> suggestedQuestions) {
}

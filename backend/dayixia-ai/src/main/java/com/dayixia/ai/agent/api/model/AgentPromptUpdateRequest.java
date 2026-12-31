package com.dayixia.ai.agent.api.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.nio.charset.StandardCharsets;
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

    /**
     * 系统提示词 UTF-8 字节上限。
     */
    public static final int MAX_SYSTEM_PROMPT_BYTES = 16 * 1024;

    /**
     * 校验系统提示词 UTF-8 字节数，供 Bean Validation 的 {@link Max} 约束使用。
     *
     * @return 系统提示词 UTF-8 字节数
     */
    @JsonIgnore
    @Max(value = MAX_SYSTEM_PROMPT_BYTES, message = "systemPrompt must be at most 16384 UTF-8 bytes")
    public int getSystemPromptUtf8Bytes() {
        return systemPrompt == null ? 0 : systemPrompt.getBytes(StandardCharsets.UTF_8).length;
    }
}

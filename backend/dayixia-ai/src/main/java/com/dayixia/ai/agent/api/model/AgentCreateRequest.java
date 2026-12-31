package com.dayixia.ai.agent.api.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.*;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 新建智能体入参。
 *
 * @param name               名称，1–64 字符，未删除记录内唯一
 * @param description        简介，0–512 字符
 * @param icon               图标 key 或 emoji，0–64 字符
 * @param systemPrompt       系统提示词，UTF-8 不超过 16 KB
 * @param modelIds           模型 ID 列表，至少 1 个
 * @param defaultModelId     默认模型 ID，必须属于 {@code modelIds}
 * @param skillIds           技能 ID 列表，默认空
 * @param toolKeys           工具名列表，默认空
 * @param welcomeMessage     欢迎语，0–2048 字符
 * @param suggestedQuestions 推荐问题，最多 6 条，每条 0–200 字符
 * @param sort               排序值 0–9999，默认 0
 */
public record AgentCreateRequest(
        @NotBlank @Size(max = 64) String name,
        @Size(max = 512) String description,
        @Size(max = 64) String icon,
        @NotBlank String systemPrompt,
        @NotEmpty List<Long> modelIds,
        @NotNull Long defaultModelId,
        List<Long> skillIds,
        List<String> toolKeys,
        @Size(max = 2048) String welcomeMessage,
        @Size(max = 6) List<@Size(max = 200) String> suggestedQuestions,
        @Min(0) @Max(9999) Integer sort) {

    /**
     * 校验系统提示词 UTF-8 字节数，供 Bean Validation 的 {@link Max} 约束使用。
     *
     * @return 系统提示词 UTF-8 字节数
     */
    @JsonIgnore
    @Max(value = AgentPromptUpdateRequest.MAX_SYSTEM_PROMPT_BYTES,
            message = "systemPrompt must be at most 16384 UTF-8 bytes")
    public int getSystemPromptUtf8Bytes() {
        return systemPrompt == null ? 0 : systemPrompt.getBytes(StandardCharsets.UTF_8).length;
    }
}

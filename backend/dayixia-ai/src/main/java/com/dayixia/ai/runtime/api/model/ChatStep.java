package com.dayixia.ai.runtime.api.model;

import com.dayixia.ai.runtime.api.enums.ChatStepType;
import com.dayixia.ai.skill.api.model.SkillUseMeta;

import java.util.List;

/**
 * 运行时步骤：模型输出或工具结果。
 *
 * @param type        步骤类型
 * @param content     用户可见正文；纯工具调用的模型输出为空串
 * @param toolCalls   模型输出的工具调用列表
 * @param toolCallId  工具结果对应的调用 ID
 * @param toolName    工具结果对应的工具名
 * @param skillUse    技能工具成功执行时的版本元信息
 * @param tokenCount  最终模型输出的 completion token 数
 */
public record ChatStep(
        ChatStepType type,
        String content,
        List<ChatToolCall> toolCalls,
        String toolCallId,
        String toolName,
        SkillUseMeta skillUse,
        Integer tokenCount) {

    public ChatStep {
        content = content == null ? "" : content;
        toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
    }

    /**
     * 构造模型输出步骤。
     *
     * @param content    输出正文
     * @param toolCalls  工具调用列表
     * @param tokenCount completion token 数，可为 null
     * @return 模型输出步骤
     */
    public static ChatStep modelOutput(String content, List<ChatToolCall> toolCalls, Integer tokenCount) {
        return new ChatStep(ChatStepType.MODEL_OUTPUT, content, toolCalls, "", "", null, tokenCount);
    }

    /**
     * 构造工具结果步骤。
     *
     * @param toolCallId 工具调用 ID
     * @param toolName   工具名
     * @param content    工具结果正文
     * @param skillUse   技能使用元信息，可为 null
     * @return 工具结果步骤
     */
    public static ChatStep toolResult(String toolCallId, String toolName, String content, SkillUseMeta skillUse) {
        return new ChatStep(ChatStepType.TOOL_RESULT, content, List.of(), toolCallId, toolName, skillUse, null);
    }
}

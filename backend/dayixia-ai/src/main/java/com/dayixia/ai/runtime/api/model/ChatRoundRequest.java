package com.dayixia.ai.runtime.api.model;

import java.util.List;

/**
 * 一轮对话运行时请求。
 *
 * @param sessionId     会话 ID
 * @param agentId       智能体 ID
 * @param agentName     智能体名称快照
 * @param systemPrompt  系统提示词
 * @param modelId       模型 ID
 * @param modelName     模型名称快照
 * @param toolKeys      挂载工具键
 * @param skillNames    挂载技能名
 * @param ownerUserId   项目属主用户 ID
 * @param projectId     项目 ID
 * @param history       历史上下文项
 * @param content       当前用户消息正文
 */
public record ChatRoundRequest(
        Long sessionId,
        Long agentId,
        String agentName,
        String systemPrompt,
        Long modelId,
        String modelName,
        List<String> toolKeys,
        List<String> skillNames,
        Long ownerUserId,
        Long projectId,
        List<ChatHistoryItem> history,
        String content) {

    public ChatRoundRequest {
        toolKeys = toolKeys == null ? List.of() : List.copyOf(toolKeys);
        skillNames = skillNames == null ? List.of() : List.copyOf(skillNames);
        history = history == null ? List.of() : List.copyOf(history);
        content = content == null ? "" : content;
    }
}

package com.dayixia.ai.runtime.api.model;

import com.dayixia.ai.agent.api.model.AgentCompactionConfig;

import java.util.List;

/**
 * 一轮对话运行时请求。
 *
 * @param sessionId        会话 ID
 * @param content          本轮用户输入正文
 * @param clientMessageId  本轮用户输入幂等键
 * @param agentId          智能体 ID
 * @param agentName        智能体名称快照
 * @param systemPrompt     系统提示词
 * @param modelId          模型 ID
 * @param modelName        模型名称快照
 * @param toolKeys         挂载工具键
 * @param skillNames       挂载技能名
 * @param ownerUserId      项目属主用户 ID
 * @param projectId        项目 ID
 * @param projectName      项目逻辑名称
 * @param compactionConfig 智能体上下文压缩配置
 */
public record ChatRoundRequest(
        Long sessionId,
        String content,
        String clientMessageId,
        Long agentId,
        String agentName,
        String systemPrompt,
        Long modelId,
        String modelName,
        List<String> toolKeys,
        List<String> skillNames,
        Long ownerUserId,
        Long projectId,
        String projectName,
        AgentCompactionConfig compactionConfig) {

    public ChatRoundRequest {
        content = content == null ? "" : content;
        clientMessageId = clientMessageId == null ? "" : clientMessageId;
        toolKeys = toolKeys == null ? List.of() : List.copyOf(toolKeys);
        skillNames = skillNames == null ? List.of() : List.copyOf(skillNames);
        projectName = projectName == null ? "" : projectName;
    }
}

package com.dayixia.ai.agent.api.model;

import java.util.List;

/**
 * 运行时智能体契约：对话层据此组装系统提示词、模型、技能与工具。
 *
 * @param agentId            智能体 ID
 * @param name               名称
 * @param systemPrompt       系统提示词
 * @param modelId            默认模型 ID
 * @param modelName          默认模型展示名快照
 * @param skillNames         可用技能名（未删除 + 已启用 + 已挂载）
 * @param toolKeys           可用工具名（{@code @Tool#name}，已过滤未知项）
 * @param welcomeMessage     欢迎语
 * @param suggestedQuestions 推荐问题
 * @param knowledgeBaseIds   知识库 ID，本轮固定空列表
 * @param compactionConfig   上下文压缩配置
 */
public record AgentSpec(
        Long agentId,
        String name,
        String systemPrompt,
        Long modelId,
        String modelName,
        List<String> skillNames,
        List<String> toolKeys,
        String welcomeMessage,
        List<String> suggestedQuestions,
        List<Long> knowledgeBaseIds,
        AgentCompactionConfig compactionConfig) {
}

package com.dayixia.ai.agent.api.model;

import java.util.List;

/**
 * 智能体详情出参。
 *
 * @param id                 智能体 ID
 * @param name               名称
 * @param description        简介
 * @param icon               图标 key 或 emoji
 * @param systemPrompt       系统提示词
 * @param modelId            默认模型 ID
 * @param modelName          默认模型展示名
 * @param modelChannelName   默认模型所属通道名称
 * @param modelCount         已绑定模型数量
 * @param models             已绑定模型列表
 * @param welcomeMessage     欢迎语
 * @param suggestedQuestions 推荐问题
 * @param skills             挂载技能
 * @param toolKeys           挂载工具名
 * @param status             状态库值：0-停用，1-启用
 * @param sort               排序值
 * @param bound              是否被任一渠道账号绑定
 * @param createTime         创建时间，yyyy-MM-dd HH:mm:ss
 * @param updateTime         更新时间，yyyy-MM-dd HH:mm:ss
 * @param compactionConfig   上下文压缩配置
 */
public record AgentDetailVO(
        Long id,
        String name,
        String description,
        String icon,
        String systemPrompt,
        Long modelId,
        String modelName,
        String modelChannelName,
        int modelCount,
        List<AgentModelVO> models,
        String welcomeMessage,
        List<String> suggestedQuestions,
        List<AgentSkillVO> skills,
        List<String> toolKeys,
        Integer status,
        Integer sort,
        boolean bound,
        String createTime,
        String updateTime,
        AgentCompactionConfig compactionConfig) {
}

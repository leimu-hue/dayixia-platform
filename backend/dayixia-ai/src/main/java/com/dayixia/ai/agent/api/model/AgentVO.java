package com.dayixia.ai.agent.api.model;

/**
 * 智能体摘要出参。
 *
 * @param id               智能体 ID
 * @param name             名称
 * @param description      简介
 * @param icon             图标 key 或 emoji
 * @param status           状态库值：0-停用，1-启用
 * @param sort             排序值
 * @param modelId          默认模型 ID
 * @param modelName        默认模型展示名
 * @param modelChannelName 默认模型所属通道名称
 * @param modelCount       已绑定模型数量
 * @param skillCount       当前挂载技能数
 * @param toolCount        当前挂载工具数
 * @param bound            是否被任一渠道账号绑定
 * @param updateTime       更新时间，yyyy-MM-dd HH:mm:ss
 */
public record AgentVO(
        Long id,
        String name,
        String description,
        String icon,
        Integer status,
        Integer sort,
        Long modelId,
        String modelName,
        String modelChannelName,
        int modelCount,
        int skillCount,
        int toolCount,
        boolean bound,
        String updateTime) {
}

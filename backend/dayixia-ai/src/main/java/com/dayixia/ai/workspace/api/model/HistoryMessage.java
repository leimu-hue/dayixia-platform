package com.dayixia.ai.workspace.api.model;

import com.dayixia.ai.runtime.api.enums.ChatHistoryItemType;

import java.util.List;
import java.util.Map;

/**
 * 模型上下文历史项：持久消息与运行时历史项之间的内部投影。
 *
 * @param id             原消息 ID
 * @param kind           历史项类型
 * @param content        正文
 * @param toolCalls      助手工具调用列表
 * @param toolCallId     工具结果对应的调用 ID
 * @param toolName       工具结果对应的工具名
 * @param fullContent    是否完整内容（不做 16KB 截断）
 * @param noticeType     系统通知子类型
 * @param noticeData     系统通知结构化数据
 * @param skillId        技能 ID；非技能工具结果为 0
 * @param skillName      技能名称；非技能工具结果为空串
 * @param skillVersionId 技能版本 ID；非技能工具结果为 0
 * @param skillRevision  技能版本修订号；非技能工具结果为 0
 */
public record HistoryMessage(
        Long id,
        ChatHistoryItemType kind,
        String content,
        List<MessageToolCallVO> toolCalls,
        String toolCallId,
        String toolName,
        boolean fullContent,
        String noticeType,
        Map<String, Object> noticeData,
        Long skillId,
        String skillName,
        Long skillVersionId,
        Integer skillRevision) {
}

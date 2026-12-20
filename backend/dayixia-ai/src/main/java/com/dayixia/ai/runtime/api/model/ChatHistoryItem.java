package com.dayixia.ai.runtime.api.model;

import com.dayixia.ai.runtime.api.enums.ChatHistoryItemType;

import java.util.List;

/**
 * 运行时模型上下文历史项；不写入 workspace 数据库，也不作为外部 API 类型。
 *
 * @param type        历史项类型
 * @param content     正文
 * @param toolCalls   助手工具调用列表
 * @param toolCallId  工具结果对应的调用 ID
 * @param toolName    工具结果对应的工具名
 * @param fullContent 是否跳过 16KB 防御性截断
 * @param noticeType  系统通知子类型
 * @param noticeData  系统通知结构化 JSON 文本
 */
public record ChatHistoryItem(
        ChatHistoryItemType type,
        String content,
        List<ChatToolCall> toolCalls,
        String toolCallId,
        String toolName,
        boolean fullContent,
        String noticeType,
        String noticeData) {

    public ChatHistoryItem {
        content = content == null ? "" : content;
        toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
        toolCallId = toolCallId == null ? "" : toolCallId;
        toolName = toolName == null ? "" : toolName;
        noticeType = noticeType == null ? "" : noticeType;
        noticeData = noticeData == null ? "" : noticeData;
    }

    /**
     * 构造用户输入历史项。
     *
     * @param content 正文
     * @return 用户输入历史项
     */
    public static ChatHistoryItem user(String content) {
        return new ChatHistoryItem(ChatHistoryItemType.USER, content, List.of(), "", "", false, "", "");
    }

    /**
     * 构造助手输出历史项。
     *
     * @param content   正文
     * @param toolCalls 工具调用列表
     * @return 助手输出历史项
     */
    public static ChatHistoryItem assistant(String content, List<ChatToolCall> toolCalls) {
        return new ChatHistoryItem(ChatHistoryItemType.ASSISTANT, content, toolCalls, "", "", false, "", "");
    }

    /**
     * 构造工具结果历史项。
     *
     * @param toolCallId  工具调用 ID
     * @param toolName    工具名
     * @param content     正文
     * @param fullContent 是否完整内容
     * @return 工具结果历史项
     */
    public static ChatHistoryItem tool(String toolCallId, String toolName, String content, boolean fullContent) {
        return new ChatHistoryItem(ChatHistoryItemType.TOOL, content, List.of(), toolCallId, toolName,
                fullContent, "", "");
    }

    /**
     * 构造上下文摘要历史项。
     *
     * @param content 摘要正文
     * @return 上下文摘要历史项
     */
    public static ChatHistoryItem contextSummary(String content) {
        return new ChatHistoryItem(ChatHistoryItemType.CONTEXT_SUMMARY, content, List.of(), "", "", true, "", "");
    }

    /**
     * 构造系统通知历史项。
     *
     * @param content    通知正文
     * @param noticeType 通知子类型
     * @param noticeData 通知结构化 JSON 文本
     * @return 系统通知历史项
     */
    public static ChatHistoryItem systemNotice(String content, String noticeType, String noticeData) {
        return new ChatHistoryItem(ChatHistoryItemType.SYSTEM_NOTICE, content, List.of(), "", "", true,
                noticeType, noticeData);
    }
}

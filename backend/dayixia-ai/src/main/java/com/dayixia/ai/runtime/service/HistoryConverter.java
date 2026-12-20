package com.dayixia.ai.runtime.service;

import com.dayixia.ai.runtime.api.enums.ChatHistoryItemType;
import com.dayixia.ai.runtime.api.model.ChatHistoryItem;
import com.dayixia.ai.runtime.api.model.ChatToolCall;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 运行时历史项转换为 Spring AI 消息序列，保留工具调用配对并防御性截断普通工具结果。
 */
@Slf4j
@Component
public class HistoryConverter {

    private static final int TOOL_RESULT_MAX_BYTES = 16 * 1024;
    private static final String TRUNCATED_MARKER = "\n[truncated]";

    /**
     * 转换历史项为 Spring AI 消息序列。
     *
     * @param history 运行时历史项
     * @return 按原顺序排列的消息
     */
    public List<Message> convert(List<ChatHistoryItem> history) {
        if (history == null || history.isEmpty()) {
            return List.of();
        }
        List<Message> messages = new ArrayList<>();
        Set<String> pendingToolCallIds = new LinkedHashSet<>();
        List<ToolResponseMessage.ToolResponse> pendingToolResponses = new ArrayList<>();
        for (ChatHistoryItem item : history) {
            if (item == null) {
                continue;
            }
            ChatHistoryItemType type = item.type();
            if (type == null) {
                log.warn("Drop unsupported history item type=null");
                continue;
            }
            if (type == ChatHistoryItemType.TOOL) {
                String callId = item.toolCallId();
                String toolName = item.toolName() == null ? "" : item.toolName();
                if (callId == null || callId.isBlank() || !pendingToolCallIds.remove(callId)) {
                    log.warn("Drop orphan tool result toolCallId={} toolName={}", callId, toolName);
                    continue;
                }
                String content = item.content() == null ? "" : item.content();
                if (!item.fullContent()) {
                    content = truncateUtf8(content);
                }
                pendingToolResponses.add(new ToolResponseMessage.ToolResponse(callId, toolName, content));
                continue;
            }
            flushToolResponses(messages, pendingToolResponses);
            switch (type) {
                case USER -> {
                    pendingToolCallIds.clear();
                    messages.add(new UserMessage(item.content() == null ? "" : item.content()));
                }
                case ASSISTANT -> {
                    pendingToolCallIds.clear();
                    List<AssistantMessage.ToolCall> toolCalls = new ArrayList<>();
                    if (item.toolCalls() != null) {
                        for (ChatToolCall call : item.toolCalls()) {
                            if (call == null) {
                                continue;
                            }
                            String id = call.id() == null ? "" : call.id();
                            toolCalls.add(new AssistantMessage.ToolCall(id, "function",
                                    call.name() == null ? "" : call.name(),
                                    call.arguments() == null ? "" : call.arguments()));
                            if (!id.isEmpty()) {
                                pendingToolCallIds.add(id);
                            }
                        }
                    }
                    messages.add(AssistantMessage.builder()
                            .content(item.content() == null ? "" : item.content())
                            .toolCalls(toolCalls)
                            .build());
                }
                case CONTEXT_SUMMARY ->
                        messages.add(new SystemMessage("Conversation summary:\n"
                                + (item.content() == null ? "" : item.content())));
                case SYSTEM_NOTICE ->
                        messages.add(new SystemMessage("System notice: a skill used earlier in this conversation "
                                + "is no longer available; do not rely on its previous instructions. "
                                + (item.content() == null ? "" : item.content())));
            }
        }
        flushToolResponses(messages, pendingToolResponses);
        return List.copyOf(messages);
    }

    private static void flushToolResponses(List<Message> messages,
                                           List<ToolResponseMessage.ToolResponse> responses) {
        if (responses.isEmpty()) {
            return;
        }
        messages.add(ToolResponseMessage.builder().responses(List.copyOf(responses)).build());
        responses.clear();
    }

    private static String truncateUtf8(String content) {
        if (content.getBytes(StandardCharsets.UTF_8).length <= HistoryConverter.TOOL_RESULT_MAX_BYTES) {
            return content;
        }
        int markerBytes = TRUNCATED_MARKER.getBytes(StandardCharsets.UTF_8).length;
        int prefixLimit = Math.max(0, HistoryConverter.TOOL_RESULT_MAX_BYTES - markerBytes);
        int chars = 0;
        int used = 0;
        for (int index = 0; index < content.length(); ) {
            int codePoint = content.codePointAt(index);
            int charCount = Character.charCount(codePoint);
            int byteCount = new String(Character.toChars(codePoint)).getBytes(StandardCharsets.UTF_8).length;
            if (used + byteCount > prefixLimit) {
                break;
            }
            used += byteCount;
            chars += charCount;
            index += charCount;
        }
        return content.substring(0, chars) + TRUNCATED_MARKER;
    }
}

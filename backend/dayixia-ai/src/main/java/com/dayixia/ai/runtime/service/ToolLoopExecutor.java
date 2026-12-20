package com.dayixia.ai.runtime.service;

import com.dayixia.ai.runtime.api.exception.ChatRoundExecutionException;
import com.dayixia.ai.runtime.api.model.*;
import com.dayixia.ai.runtime.config.ChatProperties;
import com.dayixia.ai.tool.ToolRegistry;
import com.dayixia.ai.tool.sandbox.Sandbox;
import com.dayixia.ai.skill.api.model.SkillUseMeta;
import com.dayixia.ai.tool.support.SkillUseRecorder;
import com.dayixia.ai.tool.support.ToolContexts;
import com.dayixia.ai.tool.support.ToolErrors;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientAttributes;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 手动驱动模型与工具循环：显式执行工具调用并逐次收集步骤、用量与技能版本元信息。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ToolLoopExecutor {

    private static final String USAGE_TYPE_CHAT = "CHAT";
    private static final String SOURCE_REPORTED = "REPORTED";
    private static final String TRUNCATED_MARKER = "\n[truncated]";

    private final ToolRegistry toolRegistry;
    private final ChatProperties chatProperties;

    /**
     * 执行一轮模型与工具循环。
     *
     * @param request         运行时请求
     * @param chatClient      已构建的对话客户端
     * @param sandbox         项目沙箱
     * @param initialMessages 初始消息序列（系统提示、历史、当前用户输入）
     * @param deadlineNanos   本轮截止时间（纳秒时间戳）
     * @return 有序步骤与逐次调用用量
     */
    public ChatRoundResult execute(ChatRoundRequest request, ChatClient chatClient, Sandbox sandbox,
                                   List<Message> initialMessages, long deadlineNanos) {
        Map<String, ToolCallback> callbacks = toolRegistry.toolCallbacks(request.toolKeys());
        List<ChatStep> steps = new ArrayList<>();
        List<ModelUsage> usages = new ArrayList<>();
        List<Message> messages = new ArrayList<>(initialMessages);
        int callNo = 0;
        int toolIterations = 0;
        int maxIterations = chatProperties.maxToolIterations() == null ? 8 : chatProperties.maxToolIterations();
        int promptMaxBytes = chatProperties.toolResultMaxBytes();
        int storeMaxBytes = chatProperties.toolResultStoreMaxBytes();
        while (true) {
            ensureBeforeDeadline(deadlineNanos, usages);
            ChatResponse response;
            try {
                response = callModel(chatClient, messages, callbacks);
            } catch (BusinessException e) {
                throw failure(mapModelError(e), usages);
            } catch (RuntimeException e) {
                log.warn("Model call failed sessionId={} agentId={} callNo={}",
                        request.sessionId(), request.agentId(), callNo + 1, e);
                throw failure(new BusinessException(ErrorCode.AI_CHAT_FAILED, e), usages);
            }
            if (response == null || response.getResults().isEmpty()) {
                throw failure(new BusinessException(ErrorCode.AI_CHAT_FAILED), usages);
            }
            Generation generation = response.getResult();
            AssistantMessage assistant = generation == null ? null : generation.getOutput();
            if (assistant == null) {
                throw failure(new BusinessException(ErrorCode.AI_CHAT_FAILED), usages);
            }
            String text = assistant.getText() == null ? "" : assistant.getText();
            assistant.getToolCalls();
            List<AssistantMessage.ToolCall> toolCalls = assistant.getToolCalls();
            callNo++;
            ModelUsage usage = extractUsage(callNo, request, response);
            usages.add(usage);
            if (System.nanoTime() > deadlineNanos) {
                throw failure(new BusinessException(ErrorCode.AI_CHAT_FAILED), usages);
            }
            if (toolCalls.isEmpty()) {
                if (text.isBlank()) {
                    throw failure(new BusinessException(ErrorCode.AI_CHAT_FAILED), usages);
                }
                steps.add(ChatStep.modelOutput(text, List.of(), toIntToken(usage.completionTokens())));
                return new ChatRoundResult(steps, usages);
            }
            if (toolIterations >= maxIterations) {
                throw failure(new BusinessException(ErrorCode.AI_CHAT_TOOL_LIMIT), usages);
            }
            toolIterations++;
            List<ChatToolCall> stepToolCalls = new ArrayList<>(toolCalls.size());
            for (AssistantMessage.ToolCall call : toolCalls) {
                stepToolCalls.add(new ChatToolCall(call.id(), call.name(), call.arguments()));
            }
            steps.add(ChatStep.modelOutput(text, stepToolCalls, null));
            messages.add(AssistantMessage.builder()
                    .content(text)
                    .toolCalls(toolCalls)
                    .build());
            List<ToolResponseMessage.ToolResponse> toolResponses = new ArrayList<>(toolCalls.size());
            for (AssistantMessage.ToolCall call : toolCalls) {
                String toolCallId = call.id();
                String toolName = call.name();
                String arguments = call.arguments();
                SkillUseRecorder recorder = new SkillUseRecorder();
                String rawResult;
                try {
                    ToolCallback callback = callbacks.get(toolName);
                    if (callback == null) {
                        log.warn("Unknown or unmounted tool invoked toolName={} sessionId={}",
                                toolName, request.sessionId());
                        rawResult = ToolErrors.of(ErrorCode.AGENT_TOOL_UNKNOWN);
                    } else {
                        ToolContext toolContext = ToolContexts.of(sandbox, request.skillNames(),
                                request.agentId(), request.sessionId(), recorder);
                        rawResult = callback.call(arguments, toolContext);
                    }
                } catch (BusinessException e) {
                    log.warn("Tool business failure toolName={} sessionId={} errorCode={}",
                            toolName, request.sessionId(), e.getErrorCode());
                    rawResult = ToolErrors.of(e.getErrorCode());
                } catch (RuntimeException e) {
                    Throwable cause = e.getCause();
                    if (cause instanceof BusinessException business) {
                        log.warn("Tool business failure toolName={} sessionId={} errorCode={}",
                                toolName, request.sessionId(), business.getErrorCode());
                        rawResult = ToolErrors.of(business.getErrorCode());
                    } else {
                        log.warn("Tool execution failed toolName={} sessionId={}",
                                toolName, request.sessionId(), e);
                        rawResult = ToolErrors.of(ErrorCode.SYSTEM_BUSY);
                    }
                }
                SkillUseMeta skillUse = recorder.drain();
                String modelResult = truncateUtf8(rawResult, promptMaxBytes);
                String storedResult = truncateUtf8(rawResult, storeMaxBytes);
                steps.add(ChatStep.toolResult(toolCallId, toolName, storedResult, skillUse));
                toolResponses.add(new ToolResponseMessage.ToolResponse(toolCallId, toolName, modelResult));
            }
            messages.add(ToolResponseMessage.builder().responses(List.copyOf(toolResponses)).build());
        }
    }

    private static void ensureBeforeDeadline(long deadlineNanos, List<ModelUsage> usages) {
        if (System.nanoTime() > deadlineNanos) {
            throw failure(new BusinessException(ErrorCode.AI_CHAT_FAILED), usages);
        }
    }

    private ChatResponse callModel(ChatClient chatClient, List<Message> messages,
                                   Map<String, ToolCallback> callbacks) {
        ChatClient.ChatClientRequestSpec spec = chatClient.prompt()
                .messages(messages)
                // 工具由本类手动执行并逐次记录步骤，关闭 ChatClient 内部自动工具循环
                .advisors(advisors -> advisors.param(
                        ChatClientAttributes.TOOL_CALLING_ADVISOR_AUTO_REGISTER.getKey(), Boolean.FALSE));
        if (!callbacks.isEmpty()) {
            spec.tools(callbacks.values().toArray());
        }
        return spec.call().chatResponse();
    }

    private ModelUsage extractUsage(int callNo, ChatRoundRequest request, ChatResponse response) {
        Usage usage = response.getMetadata().getUsage();
        Integer prompt = usage.getPromptTokens();
        Integer completion = usage.getCompletionTokens();
        long promptTokens = Math.max(0L, prompt);
        long completionTokens = Math.max(0L, completion);
        return new ModelUsage(
                callNo,
                USAGE_TYPE_CHAT,
                request.modelId() == null ? 0L : request.modelId(),
                request.modelName() == null ? "" : request.modelName(),
                promptTokens,
                completionTokens,
                SOURCE_REPORTED);
    }

    private static BusinessException mapModelError(BusinessException e) {
        if (e.getErrorCode() == ErrorCode.AI_CHAT_TOOL_LIMIT) {
            return e;
        }
        log.warn("Model call failed with business error errorCode={}", e.getErrorCode(), e);
        return new BusinessException(ErrorCode.AI_CHAT_FAILED, e);
    }

    private static ChatRoundExecutionException failure(BusinessException error, List<ModelUsage> usages) {
        return new ChatRoundExecutionException(error, usages);
    }

    private static int toIntToken(long value) {
        return value > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) Math.max(0L, value);
    }

    private static String truncateUtf8(String content, int maxBytes) {
        if (content == null) {
            return "";
        }
        if (maxBytes <= 0) {
            return "";
        }
        if (content.getBytes(StandardCharsets.UTF_8).length <= maxBytes) {
            return content;
        }
        int markerBytes = TRUNCATED_MARKER.getBytes(StandardCharsets.UTF_8).length;
        int prefixLimit = Math.max(0, maxBytes - markerBytes);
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
        String prefix = content.substring(0, chars);
        return prefix + TRUNCATED_MARKER;
    }
}

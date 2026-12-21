package com.dayixia.server.chat;

import com.dayixia.ai.agent.api.AgentSpecProvider;
import com.dayixia.ai.agent.api.model.AgentSpec;
import com.dayixia.ai.runtime.api.ChatRoundRunner;
import com.dayixia.ai.runtime.api.enums.ChatHistoryItemType;
import com.dayixia.ai.runtime.api.enums.ChatStepType;
import com.dayixia.ai.runtime.api.exception.ChatRoundExecutionException;
import com.dayixia.ai.runtime.api.model.*;
import com.dayixia.ai.runtime.config.ChatProperties;
import com.dayixia.ai.workspace.api.*;
import com.dayixia.ai.workspace.api.enums.MessageStatus;
import com.dayixia.ai.workspace.api.enums.PlatformNoticeType;
import com.dayixia.ai.workspace.api.enums.ProjectInitStatus;
import com.dayixia.ai.workspace.api.model.*;
import com.dayixia.ai.workspace.entity.AiMessage;
import com.dayixia.ai.workspace.service.ModelUsageEventService;
import com.dayixia.ai.workspace.support.Utf8Truncation;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.claim.ClaimGrant;
import com.dayixia.common.claim.ClaimTokenGranter;
import com.dayixia.common.enums.ClaimDomain;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.common.i18n.MessageHelper;
import com.dayixia.common.mapping.MappingSupport;
import com.dayixia.server.chat.model.MessageSendResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 一轮对话用例编排：前置校验、生成互斥、幂等回放、历史加载、运行时调用、步骤与用量落库、失败兜底。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProjectChatService {

    private static final int MAX_CLIENT_MESSAGE_ID_LENGTH = 64;
    private static final Pattern SECRET_PATTERN = Pattern.compile(
            "(?i)(api[_-]?key|token|secret|password|authorization|sk-[a-z0-9_-]{8,})\\s*[:=]?\\s*\\S*");

    private final ProjectService projectService;
    private final SessionService sessionService;
    private final MessageService messageService;
    private final ModelUsageEventService modelUsageEventService;
    private final ProjectFileService projectFileService;
    private final SessionSkillService sessionSkillService;
    private final AgentSpecProvider agentSpecProvider;
    private final ChatRoundRunner chatRoundRunner;
    private final ChatProperties chatProperties;
    private final MessageHelper messageHelper;
    private final ObjectMapper objectMapper;
    private final ClaimTokenGranter claimTokenGranter;

    /**
     * 发送一条用户消息并同步完成一轮对话。
     *
     * @param userId          当前登录用户 ID
     * @param projectId       项目 ID
     * @param sessionId       会话 ID
     * @param content         消息正文
     * @param clientMessageId 可选幂等键
     * @return 本轮消息列表
     */
    public MessageSendResult send(Long userId, Long projectId, Long sessionId, String content,
                                  String clientMessageId) {
        if (userId == null || userId <= 0) {
            throw new BusinessException(ErrorCode.NOT_LOGGED_IN);
        }
        ProjectDetail project = projectService.getOwned(userId, projectId);
        if (ProjectInitStatus.IMPORTING.code().equals(project.initStatus())) {
            throw new BusinessException(ErrorCode.PROJECT_IMPORTING);
        }
        if (ProjectInitStatus.FAILED.code().equals(project.initStatus())) {
            throw new BusinessException(ErrorCode.PROJECT_INIT_FAILED);
        }
        String normalizedContent = content == null ? "" : content.trim();
        if (normalizedContent.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "content");
        }
        if (normalizedContent.getBytes(StandardCharsets.UTF_8).length > chatProperties.maxContentBytes()) {
            throw new BusinessException(ErrorCode.MSG_CONTENT_TOO_LONG);
        }
        if (clientMessageId != null && !clientMessageId.isBlank()
                && clientMessageId.length() > MAX_CLIENT_MESSAGE_ID_LENGTH) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "clientMessageId");
        }
        SessionRef session = sessionService.requireActive(userId, projectId, sessionId);
        ClaimGrant grant = claimTokenGranter.grant(ClaimDomain.SESSION_GENERATING);
        LocalDateTime acquiredAt = grant.grantedAt();
        String generatingToken = grant.token();
        boolean acquired = sessionService.tryAcquireGenerating(sessionId, generatingToken, acquiredAt,
                chatProperties.staleAfter() == null ? Duration.ofMinutes(10) : chatProperties.staleAfter());
        if (!acquired) {
            throw new BusinessException(ErrorCode.SESSION_GENERATING);
        }
        try {
            AgentSpec agent = agentSpecProvider.resolveByChannelAccountId(session.channelAccountId());
            projectFileService.assertWithinLimit(userId, projectId);
            sessionSkillService.reconcile(sessionId, agent.skillNames());
            UserAppendResult append = messageService.appendUser(sessionId, userId, normalizedContent,
                    clientMessageId);
            int toolResultBytes = chatProperties.toolResultMaxBytes();
            if (append.duplicate()) {
                List<MessageVO> replayed = messageService.replayByIdempotencyKey(sessionId,
                        append.message().getClientMessageId(), toolResultBytes);
                return new MessageSendResult(replayed);
            }
            Long userMessageId = append.message().getId();
            ChatHistoryWindow window = messageService.loadModelContext(sessionId, userMessageId,
                    chatProperties.history().maxTurns(), chatProperties.history().maxTokens(),
                    toolResultBytes, agent.skillNames());
            List<ChatHistoryItem> history = toRuntimeHistory(window);
            ChatRoundRequest request = new ChatRoundRequest(
                    sessionId,
                    agent.agentId(),
                    agent.name(),
                    agent.systemPrompt(),
                    agent.modelId(),
                    agent.modelName(),
                    agent.toolKeys(),
                    agent.skillNames(),
                    userId,
                    projectId,
                    history,
                    normalizedContent);
            ChatRoundResult result;
            try {
                result = chatRoundRunner.run(request);
            } catch (ChatRoundExecutionException e) {
                saveUsages(userMessageId, sessionId, e.usages());
                throw handleRuntimeFailure(sessionId, userId, userMessageId, e.businessException(), e.usages());
            } catch (BusinessException e) {
                throw handleRuntimeFailure(sessionId, userId, userMessageId, e, List.of());
            } catch (RuntimeException e) {
                log.error("Unexpected chat runtime failure sessionId={} userMessageId={}",
                        sessionId, userMessageId, e);
                throw handleRuntimeFailure(sessionId, userId, userMessageId,
                        new BusinessException(ErrorCode.AI_CHAT_FAILED, e), List.of());
            }
            try {
                messageService.appendSteps(sessionId, userId, agent, result.steps());
            } catch (RuntimeException e) {
                saveUsages(userMessageId, sessionId, result.usages());
                log.error("Failed to persist chat steps sessionId={} userMessageId={}",
                        sessionId, userMessageId, e);
                try {
                    messageService.appendPlatformNotice(sessionId, userId,
                            PlatformNoticeType.CHAT_FAILED.code(), "{}",
                            messageHelper.get(ErrorCode.SYSTEM_BUSY), MessageStatus.FAILED,
                            ErrorCode.SYSTEM_BUSY.getCode(), ErrorCode.SYSTEM_BUSY.name());
                } catch (RuntimeException noticeError) {
                    log.error("Failed to persist chat failure notice sessionId={}", sessionId, noticeError);
                }
                throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
            }
            saveUsages(userMessageId, sessionId, result.usages());
            messageService.touchLastMessageAt(sessionId, LocalDateTime.now());
            try {
                List<MessageVO> messages = messageService.replayByIdempotencyKey(sessionId,
                        append.message().getClientMessageId(), toolResultBytes);
                return new MessageSendResult(messages);
            } catch (RuntimeException queryError) {
                log.error("Failed to query persisted chat messages sessionId={} userMessageId={}",
                        sessionId, userMessageId, queryError);
                return new MessageSendResult(fallbackMessages(append.message(), agent, result, toolResultBytes));
            }
        } finally {
            try {
                sessionService.releaseGenerating(sessionId, generatingToken);
            } catch (RuntimeException releaseError) {
                log.warn("Failed to release session generating flag sessionId={}", sessionId, releaseError);
            }
        }
    }

    private List<ChatHistoryItem> toRuntimeHistory(ChatHistoryWindow window) {
        List<ChatHistoryItem> result = new ArrayList<>();
        if (window == null) {
            return result;
        }
        if (window.summaryContent() != null && !window.summaryContent().isBlank()) {
            result.add(ChatHistoryItem.contextSummary(window.summaryContent()));
        }
        if (window.items() == null) {
            return result;
        }
        for (HistoryMessage item : window.items()) {
            if (item == null || item.kind() == null) {
                continue;
            }
            List<ChatToolCall> toolCalls = new ArrayList<>();
            if (item.toolCalls() != null) {
                for (MessageToolCallVO call : item.toolCalls()) {
                    if (call != null) {
                        toolCalls.add(new ChatToolCall(call.id(), call.name(), call.arguments()));
                    }
                }
            }
            switch (item.kind()) {
                case USER -> result.add(ChatHistoryItem.user(item.content()));
                case ASSISTANT -> result.add(ChatHistoryItem.assistant(item.content(), toolCalls));
                case TOOL -> result.add(ChatHistoryItem.tool(item.toolCallId(), item.toolName(),
                        item.content(), item.fullContent()));
                case SYSTEM_NOTICE -> result.add(ChatHistoryItem.systemNotice(item.content(),
                        item.noticeType(), writeJson(item.noticeData())));
                case CONTEXT_SUMMARY -> result.add(ChatHistoryItem.contextSummary(item.content()));
            }
        }
        return result;
    }

    private String writeJson(Object value) {
        if (value == null) {
            return "";
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (RuntimeException e) {
            log.warn("Failed to serialize history notice data", e);
            return "";
        }
    }

    private void saveUsages(Long userMessageId, Long sessionId, List<ModelUsage> usages) {
        if (usages == null || usages.isEmpty()) {
            return;
        }
        try {
            modelUsageEventService.append(sessionId, userMessageId, usages);
        } catch (RuntimeException e) {
            log.error("Failed to persist model usage sessionId={} userMessageId={}", sessionId, userMessageId, e);
        }
    }

    private BusinessException handleRuntimeFailure(Long sessionId, Long userId, Long userMessageId,
                                                   BusinessException original, List<ModelUsage> usages) {
        ErrorCode code = original.getErrorCode() == ErrorCode.AI_CHAT_TOOL_LIMIT
                ? ErrorCode.AI_CHAT_TOOL_LIMIT : ErrorCode.AI_CHAT_FAILED;
        BusinessException normalized = code == original.getErrorCode()
                ? original : new BusinessException(code, original);
        String summary = truncateSummary(code.name());
        try {
            messageService.appendPlatformNotice(sessionId, userId, PlatformNoticeType.CHAT_FAILED.code(),
                    "{}", messageHelper.get(code), MessageStatus.FAILED, code.getCode(), summary);
        } catch (RuntimeException noticeError) {
            log.error("Failed to persist chat failure notice sessionId={} userMessageId={}",
                    sessionId, userMessageId, noticeError);
        }
        return normalized;
    }

    private static String truncateSummary(String raw) {
        String value = raw == null ? "" : raw;
        value = SECRET_PATTERN.matcher(value).replaceAll("****");
        StringBuilder builder = new StringBuilder(value.length());
        for (int index = 0; index < value.length(); index++) {
            char ch = value.charAt(index);
            if (!Character.isISOControl(ch)) {
                builder.append(ch);
            } else if (ch == '\n' || ch == '\r' || ch == '\t') {
                builder.append(' ');
            }
        }
        String cleaned = builder.toString().replaceAll("\\s+", " ").trim();
        return cleaned.length() > 255 ? cleaned.substring(0, 255) : cleaned;
    }

    private List<MessageVO> fallbackMessages(AiMessage userMessage, AgentSpec agent, ChatRoundResult result,
                                             int toolResultMaxBytes) {
        List<MessageVO> messages = new ArrayList<>();
        String now = MappingSupport.TIME_FORMATTER.format(LocalDateTime.now());
        String userTime = userMessage.getCreateTime() == null ? now
                : MappingSupport.TIME_FORMATTER.format(userMessage.getCreateTime());
        messages.add(new MessageVO(
                userMessage.getId(), "USER_INPUT", "", java.util.Map.of(), userMessage.getContent(), "SUCCESS",
                "", List.of(), "", "", 0, 0, "", 0L, "", 0L, 0, false, userTime));
        boolean finalAdded = false;
        List<ChatStep> steps = result.steps();
        for (int index = 0; index < steps.size(); index++) {
            ChatStep step = steps.get(index);
            if (step == null) {
                continue;
            }
            if (step.type() == ChatStepType.MODEL_OUTPUT) {
                List<MessageToolCallVO> toolCalls = new ArrayList<>();
                for (ChatToolCall call : step.toolCalls()) {
                    toolCalls.add(new MessageToolCallVO(call.id(), call.name(), call.arguments()));
                }
                boolean isFinal = index == steps.size() - 1;
                int tokens = step.tokenCount() == null ? 0 : step.tokenCount();
                messages.add(new MessageVO(
                        null, "MODEL_OUTPUT", "", java.util.Map.of(), step.content(), "SUCCESS",
                        "", toolCalls, agent.name(), agent.modelName(), isFinal ? tokens : 0, 0, "",
                        0L, "", 0L, 0, false, now));
                finalAdded = isFinal;
            } else if (step.type() == ChatStepType.TOOL_RESULT) {
                String content = Utf8Truncation.truncate(step.content(), toolResultMaxBytes).content();
                boolean truncated = step.content() != null
                        && step.content().getBytes(StandardCharsets.UTF_8).length > toolResultMaxBytes;
                var meta = step.skillUse();
                messages.add(new MessageVO(
                        null, "TOOL_RESULT", "", java.util.Map.of(), content, "SUCCESS",
                        step.toolName() == null ? "" : step.toolName(), List.of(),
                        agent.name(), agent.modelName(), 0, 0, "",
                        meta == null || meta.skillId() == null ? 0L : meta.skillId(),
                        meta == null || meta.skillName() == null ? "" : meta.skillName(),
                        meta == null || meta.versionId() == null ? 0L : meta.versionId(),
                        meta == null || meta.revision() == null ? 0 : meta.revision(),
                        truncated, now));
            }
        }
        if (!finalAdded) {
            // 兜底结果缺少最终输出时保持已落库步骤映射，不额外伪造模型输出
            return List.copyOf(messages);
        }
        return List.copyOf(messages);
    }

}

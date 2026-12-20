package com.dayixia.ai.workspace.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.dayixia.ai.agent.api.model.AgentSpec;
import com.dayixia.ai.runtime.api.model.ChatStep;
import com.dayixia.ai.runtime.api.model.ChatToolCall;
import com.dayixia.ai.runtime.api.enums.ChatHistoryItemType;
import com.dayixia.ai.runtime.api.enums.ChatStepType;
import com.dayixia.ai.runtime.config.ChatProperties;
import com.dayixia.ai.workspace.api.MessageService;
import com.dayixia.ai.workspace.api.SessionSkillCatalog;
import com.dayixia.ai.workspace.api.enums.MessageStatus;
import com.dayixia.ai.workspace.api.enums.MessageType;
import com.dayixia.ai.workspace.api.enums.PlatformNoticeType;
import com.dayixia.ai.workspace.api.model.*;
import com.dayixia.ai.workspace.converter.WorkspaceConverter;
import com.dayixia.ai.workspace.entity.AiContextSnapshot;
import com.dayixia.ai.workspace.entity.AiMessage;
import com.dayixia.ai.workspace.entity.AiSession;
import com.dayixia.ai.workspace.mapper.AiContextSnapshotMapper;
import com.dayixia.ai.workspace.mapper.AiMessageMapper;
import com.dayixia.ai.workspace.mapper.AiSessionMapper;
import com.dayixia.ai.workspace.support.Utf8Truncation;
import com.dayixia.ai.workspace.support.model.Utf8TruncationResult;
import com.dayixia.ai.workspace.support.WorkspaceMessageCodec;
import com.dayixia.ai.workspace.support.WorkspaceMessageWriter;
import com.dayixia.common.Constants;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.common.tx.TransactionHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 消息领域实现：用户输入、步骤与平台通知落库、流式快照、历史窗口、游标分页与幂等回放。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MessageServiceImpl implements MessageService {

    private static final String DEFAULT_TITLE = "新会话";
    private static final int MAX_CLIENT_MESSAGE_ID_LENGTH = 64;
    private static final int MAX_ERROR_MESSAGE_LENGTH = 255;

    private final AiMessageMapper messageMapper;
    private final AiSessionMapper sessionMapper;
    private final AiContextSnapshotMapper snapshotMapper;
    private final WorkspaceConverter converter;
    private final WorkspaceMessageCodec messageCodec;
    private final WorkspaceMessageWriter messageWriter;
    private final ChatProperties chatProperties;
    private final SessionSkillCatalog sessionSkillCatalog;
    private final MessageSource messageSource;
    private final TransactionHelper transactionHelper;

    @Override
    public UserAppendResult appendUser(Long sessionId, Long userId, String content, String clientMessageId) {
        String normalized = content == null ? "" : content.trim();
        if (normalized.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "content");
        }
        if (normalized.getBytes(StandardCharsets.UTF_8).length > chatProperties.maxContentBytes()) {
            throw new BusinessException(ErrorCode.MSG_CONTENT_TOO_LONG);
        }
        String key;
        if (clientMessageId == null || clientMessageId.isBlank()) {
            key = UUID.randomUUID().toString();
        } else {
            if (clientMessageId.length() > MAX_CLIENT_MESSAGE_ID_LENGTH) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "clientMessageId");
            }
            key = clientMessageId;
        }
        AiSession session = sessionId == null ? null : sessionMapper.selectById(sessionId);
        if (session == null) {
            throw new BusinessException(ErrorCode.SESSION_NOT_FOUND);
        }
        String messageKey = key;
        try {
            return transactionHelper.executeInTransaction(() -> {
                AiMessage message = converter.newMessage(sessionId, MessageType.USER_INPUT);
                converter.applyUserInput(message, normalized, messageKey);
                messageMapper.insert(message);
                LocalDateTime time = message.getCreateTime() == null ? LocalDateTime.now() : message.getCreateTime();
                String newTitle = DEFAULT_TITLE.equals(session.getTitle())
                        ? truncateCodePoints(normalized, chatProperties.titleMaxCodePoints()) : null;
                sessionMapper.updateById(converter.toSessionLastMessageAndTitlePatch(sessionId, time, newTitle));
                return new UserAppendResult(message, false);
            });
        } catch (DuplicateKeyException e) {
            AiMessage existing = findUserMessage(sessionId, key);
            if (existing != null) {
                return new UserAppendResult(existing, true);
            }
            throw e;
        }
    }

    @Override
    @Transactional
    public void appendSteps(Long sessionId, Long userId, AgentSpec agent, List<ChatStep> steps) {
        AiSession session = sessionId == null ? null : sessionMapper.selectById(sessionId);
        if (session == null) {
            throw new BusinessException(ErrorCode.SESSION_NOT_FOUND);
        }
        if (steps == null || steps.isEmpty()) {
            return;
        }
        Long agentId = agent == null || agent.agentId() == null ? 0L : agent.agentId();
        String agentName = agent == null || agent.name() == null ? "" : agent.name();
        Long modelId = agent == null || agent.modelId() == null ? 0L : agent.modelId();
        String modelName = agent == null || agent.modelName() == null ? "" : agent.modelName();
        LocalDateTime lastTime = null;
        int storeMaxBytes = chatProperties.toolResultStoreMaxBytes();
        for (ChatStep step : steps) {
            if (step == null) {
                continue;
            }
            AiMessage message;
            if (step.type() == ChatStepType.MODEL_OUTPUT) {
                message = converter.newMessage(sessionId, MessageType.MODEL_OUTPUT);
                converter.applyModelOutput(message, step.content() == null ? "" : step.content(),
                        serializeToolCalls(step.toolCalls()), step.tokenCount(), agentId, agentName, modelId,
                        modelName);
            } else if (step.type() == ChatStepType.TOOL_RESULT) {
                message = converter.newMessage(sessionId, MessageType.TOOL_RESULT);
                Utf8TruncationResult stored = Utf8Truncation.truncate(step.content(), storeMaxBytes);
                converter.applyToolResult(message, stored.content(),
                        step.toolCallId() == null ? "" : step.toolCallId(),
                        step.toolName() == null ? "" : step.toolName(),
                        agentId, agentName, modelId, modelName);
                if (step.skillUse() != null) {
                    converter.applySkillUse(message, step.skillUse());
                }
            } else {
                continue;
            }
            messageMapper.insert(message);
            lastTime = message.getCreateTime() == null ? LocalDateTime.now() : message.getCreateTime();
        }
        if (lastTime != null) {
            sessionMapper.updateById(converter.toSessionLastMessagePatch(sessionId, lastTime));
        }
    }

    @Override
    @Transactional
    public void appendPlatformNotice(Long sessionId, Long userId, String noticeType, String noticeData,
                                     String content, MessageStatus status, int errorCode, String errorMessage) {
        AiSession session = sessionId == null ? null : sessionMapper.selectById(sessionId);
        if (session == null) {
            throw new BusinessException(ErrorCode.SESSION_NOT_FOUND);
        }
        PlatformNoticeType parsedType = PlatformNoticeType.ofCode(noticeType);
        if (parsedType == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "noticeType");
        }
        AiMessage message = converter.newMessage(sessionId, MessageType.PLATFORM_NOTICE);
        converter.applyPlatformNotice(message, parsedType,
                noticeData == null || noticeData.isBlank() ? "{}" : noticeData,
                content == null ? "" : content,
                status == null ? MessageStatus.SUCCESS : status,
                errorCode,
                truncateChars(errorMessage == null ? "" : errorMessage, MAX_ERROR_MESSAGE_LENGTH));
        messageMapper.insert(message);
        updateSessionLastMessage(sessionId, message.getCreateTime());
    }

    @Override
    @Transactional
    public void appendSkillInvalidationNotices(List<SkillInvalidationNotice> notices) {
        if (notices == null || notices.isEmpty()) {
            return;
        }
        for (SkillInvalidationNotice notice : notices) {
            if (notice == null) {
                continue;
            }
            AiSession session = notice.sessionId() == null ? null : sessionMapper.selectById(notice.sessionId());
            if (session == null) {
                log.warn("Skip skill invalidation notice for missing or deleted session sessionId={}",
                        notice.sessionId());
                continue;
            }
            String reason = notice.reason() == null ? "" : notice.reason();
            int revision = notice.revision() == null ? 0 : notice.revision();
            String skillName = notice.skillName() == null ? "" : notice.skillName();
            String message = invalidationMessage(reason, skillName, revision, notice.versionId());
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("skillId", notice.skillId() == null ? 0L : notice.skillId());
            data.put("skillName", skillName);
            data.put("versionId", notice.versionId() == null ? 0L : notice.versionId());
            data.put("revision", revision);
            data.put("reason", reason);
            data.put("message", message);
            String noticeData = messageWriter.writeJson(data);
            AiMessage row = converter.newMessage(notice.sessionId(), MessageType.PLATFORM_NOTICE);
            converter.applyPlatformNotice(row, PlatformNoticeType.SKILL_INVALIDATED, noticeData, message,
                    MessageStatus.SUCCESS, 0, "");
            // 技能失效通知由领域事件触发的系统动作写入，审计操作人固定记 0，刻意指定非空值跳过自动填充
            converter.markSystemOperator(row, 0L);
            messageMapper.insert(row);
            updateSessionLastMessage(notice.sessionId(), row.getCreateTime());
        }
    }

    @Override
    public boolean updateStreamingContent(Long messageId, long expectedVersion, String content) {
        if (messageId == null || expectedVersion < 0) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "contentVersion");
        }
        long nextVersion = expectedVersion + 1;
        AiMessage patch = converter.toStreamingContentPatch(content == null ? "" : content, (int) nextVersion);
        int updated = messageMapper.update(patch, new LambdaUpdateWrapper<AiMessage>()
                .eq(AiMessage::getId, messageId)
                .eq(AiMessage::getMessageType, MessageType.MODEL_OUTPUT)
                .eq(AiMessage::getStatus, MessageStatus.STREAMING)
                .eq(AiMessage::getContentVersion, (int) expectedVersion));
        return updated == 1;
    }

    @Override
    public void finishStreamingMessage(Long messageId, String content, MessageStatus terminalStatus) {
        if (messageId == null || (terminalStatus != MessageStatus.SUCCESS && terminalStatus != MessageStatus.FAILED)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "terminalStatus");
        }
        AiMessage existing = messageMapper.selectById(messageId);
        if (existing == null || existing.getMessageType() != MessageType.MODEL_OUTPUT
                || existing.getStatus() != MessageStatus.STREAMING) {
            return;
        }
        AiMessage patch = converter.toMessageFinishPatch(content, terminalStatus);
        messageMapper.update(patch, new LambdaUpdateWrapper<AiMessage>()
                .eq(AiMessage::getId, messageId)
                .eq(AiMessage::getMessageType, MessageType.MODEL_OUTPUT)
                .eq(AiMessage::getStatus, MessageStatus.STREAMING));
    }

    @Override
    @Transactional(readOnly = true)
    public ChatHistoryWindow loadModelContext(Long sessionId, Long beforeMessageId, int maxTurns, int maxTokens,
                                              int toolResultMaxBytes, Collection<String> mountedSkillNames) {
        AiSession session = sessionId == null ? null : sessionMapper.selectById(sessionId);
        if (session == null) {
            throw new BusinessException(ErrorCode.SESSION_NOT_FOUND);
        }
        AiContextSnapshot snapshot = null;
        if (session.getActiveContextSnapshotId() != null && session.getActiveContextSnapshotId() > 0) {
            snapshot = snapshotMapper.selectById(session.getActiveContextSnapshotId());
            if (snapshot != null && !sessionId.equals(snapshot.getSessionId())) {
                snapshot = null;
            }
        }
        long coveredThrough = snapshot == null || snapshot.getCoveredThroughMessageId() == null
                ? 0L : snapshot.getCoveredThroughMessageId();
        LambdaQueryWrapper<AiMessage> wrapper = new LambdaQueryWrapper<AiMessage>()
                .eq(AiMessage::getSessionId, sessionId)
                .gt(AiMessage::getId, coveredThrough);
        if (beforeMessageId != null) {
            wrapper.lt(AiMessage::getId, beforeMessageId);
        }
        wrapper.orderByAsc(AiMessage::getId);
        List<AiMessage> rows = messageMapper.selectList(wrapper);
        int maxToolBytes = toolResultMaxBytes <= 0 ? chatProperties.toolResultMaxBytes() : toolResultMaxBytes;
        Collection<String> mounted = mountedSkillNames == null ? Set.of() : new LinkedHashSet<>(mountedSkillNames);
        List<List<HistoryMessage>> turns = new ArrayList<>();
        List<HistoryMessage> notices = new ArrayList<>();
        List<HistoryMessage> currentTurn = null;
        for (AiMessage row : rows) {
            MessageType type = row.getMessageType();
            if (type == MessageType.USER_INPUT) {
                currentTurn = new ArrayList<>();
                currentTurn.add(converter.toHistoryMessage(row, ChatHistoryItemType.USER,
                        row.getContent() == null ? "" : row.getContent(),
                        List.of(), "", "", false, "", Map.of()));
                turns.add(currentTurn);
            } else if (type == MessageType.MODEL_OUTPUT) {
                if (row.getStatus() != MessageStatus.SUCCESS) {
                    continue;
                }
                if (currentTurn == null) {
                    continue;
                }
                currentTurn.add(converter.toHistoryMessage(row, ChatHistoryItemType.ASSISTANT,
                        row.getContent() == null ? "" : row.getContent(),
                        messageCodec.parseToolCalls(row.getToolCalls()), "", "", false, "", Map.of()));
            } else if (type == MessageType.TOOL_RESULT) {
                if (currentTurn == null) {
                    continue;
                }
                String content;
                boolean fullContent;
                if (row.getSkillVersionId() != null && row.getSkillVersionId() > 0) {
                    SkillReplayRequest replayRequest = new SkillReplayRequest(row.getSkillId(), row.getSkillName(),
                            row.getSkillVersionId(), row.getSkillRevision(), row.getSkillDigest(), row.getSkillPath());
                    SkillReplayResult replay = reloadForReplaySafe(replayRequest, mounted, row);
                    content = replay.content() == null ? "" : replay.content();
                    fullContent = true;
                } else {
                    Utf8TruncationResult truncated = Utf8Truncation.truncate(row.getContent(), maxToolBytes);
                    content = truncated.content();
                    fullContent = false;
                }
                currentTurn.add(converter.toHistoryMessage(row, ChatHistoryItemType.TOOL, content, List.of(),
                        row.getToolCallId() == null ? "" : row.getToolCallId(),
                        row.getToolName() == null ? "" : row.getToolName(),
                        fullContent, "", Map.of()));
            } else if (type == MessageType.PLATFORM_NOTICE) {
                if (row.getNoticeType() == PlatformNoticeType.SKILL_INVALIDATED
                        && row.getStatus() == MessageStatus.SUCCESS) {
                    notices.add(converter.toHistoryMessage(row, ChatHistoryItemType.SYSTEM_NOTICE,
                            row.getContent() == null ? "" : row.getContent(),
                            List.of(), "", "", true, PlatformNoticeType.SKILL_INVALIDATED.code(),
                            messageCodec.parseNoticeData(row.getNoticeData())));
                }
            }
        }
        int charsPerToken = chatProperties.history().charsPerToken() == null
                ? 2 : chatProperties.history().charsPerToken();
        int turnsLimit = maxTurns <= 0 ? chatProperties.history().maxTurns() : maxTurns;
        int tokenBudget = maxTokens <= 0 ? chatProperties.history().maxTokens() : maxTokens;
        String summaryContent = snapshot == null || snapshot.getSummaryContent() == null
                ? "" : snapshot.getSummaryContent();
        int tokenSum = estimateTokens(summaryContent, charsPerToken);
        Deque<List<HistoryMessage>> selected = new ArrayDeque<>();
        Long earliestSelectedId = null;
        for (int index = turns.size() - 1; index >= 0; index--) {
            if (selected.size() >= turnsLimit) {
                break;
            }
            List<HistoryMessage> turn = turns.get(index);
            int turnTokens = estimateTurnTokens(turn, charsPerToken);
            if (tokenSum + turnTokens > tokenBudget) {
                break;
            }
            selected.addFirst(turn);
            tokenSum += turnTokens;
            for (HistoryMessage item : turn) {
                if (item.id() != null && (earliestSelectedId == null || item.id() < earliestSelectedId)) {
                    earliestSelectedId = item.id();
                }
            }
        }
        List<HistoryMessage> selectedNotices = new ArrayList<>();
        for (HistoryMessage notice : notices) {
            if (selected.isEmpty() || notice.id() == null || earliestSelectedId == null
                    || notice.id() >= earliestSelectedId) {
                selectedNotices.add(notice);
            }
        }
        for (HistoryMessage notice : selectedNotices) {
            tokenSum += estimateTokens(notice.content(), charsPerToken);
        }
        while (tokenSum > tokenBudget && !selectedNotices.isEmpty()) {
            HistoryMessage oldest = selectedNotices.removeFirst();
            tokenSum -= estimateTokens(oldest.content(), charsPerToken);
        }
        List<HistoryMessage> combined = new ArrayList<>();
        for (List<HistoryMessage> turn : selected) {
            combined.addAll(turn);
        }
        combined.addAll(selectedNotices);
        combined.sort(Comparator.comparing(HistoryMessage::id,
                Comparator.nullsLast(Comparator.naturalOrder())));
        return new ChatHistoryWindow(summaryContent, List.copyOf(combined));
    }

    private SkillReplayResult reloadForReplaySafe(SkillReplayRequest request, Collection<String> mounted,
                                                  AiMessage row) {
        try {
            SkillReplayResult result = sessionSkillCatalog.reloadForReplay(request, mounted);
            if (result != null && result.content() != null) {
                return result;
            }
        } catch (RuntimeException e) {
            log.warn("Skill replay reload failed skillId={} versionId={}",
                    row.getSkillId(), row.getSkillVersionId(), e);
        }
        String name = row.getSkillName() == null ? "" : row.getSkillName();
        int revision = row.getSkillRevision() == null ? 0 : row.getSkillRevision();
        String message = messageSource.getMessage("skill.replay.unavailable",
                new Object[]{name, revision}, "skill content unavailable", LocaleContextHolder.getLocale());
        return new SkillReplayResult(false, "[skill content unavailable: " + message + "]");
    }

    private static int estimateTurnTokens(List<HistoryMessage> turn, int charsPerToken) {
        int sum = 0;
        for (HistoryMessage item : turn) {
            sum += estimateTokens(item.content(), charsPerToken);
        }
        return sum;
    }

    private static int estimateTokens(String content, int charsPerToken) {
        if (content == null || content.isEmpty()) {
            return 0;
        }
        int chars = content.codePointCount(0, content.length());
        int divisor = charsPerToken <= 0 ? 2 : charsPerToken;
        return (chars + divisor - 1) / divisor;
    }

    @Override
    @Transactional
    public AiContextSnapshot appendContextSnapshot(Long sessionId, Long userId, Long coveredThroughMessageId,
                                                   String summary, Long modelId, String modelName) {
        AiSession session = sessionId == null ? null : sessionMapper.selectById(sessionId);
        if (session == null) {
            throw new BusinessException(ErrorCode.SESSION_NOT_FOUND);
        }
        if (coveredThroughMessageId == null || coveredThroughMessageId <= 0) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "coveredThroughMessageId");
        }
        AiMessage boundary = messageMapper.selectById(coveredThroughMessageId);
        if (boundary == null || !sessionId.equals(boundary.getSessionId())) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "coveredThroughMessageId");
        }
        AiMessage nextMessage = messageMapper.selectOne(new LambdaQueryWrapper<AiMessage>()
                .eq(AiMessage::getSessionId, sessionId)
                .gt(AiMessage::getId, coveredThroughMessageId)
                .orderByAsc(AiMessage::getId)
                .last("LIMIT 1"));
        if (nextMessage != null && (nextMessage.getMessageType() == MessageType.MODEL_OUTPUT
                || nextMessage.getMessageType() == MessageType.TOOL_RESULT)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "coveredThroughMessageId");
        }
        String summaryText = summary == null ? "" : summary;
        int charsPerToken = chatProperties.history().charsPerToken() == null
                ? 2 : chatProperties.history().charsPerToken();
        int maxTokens = chatProperties.history().maxTokens() == null
                ? Integer.MAX_VALUE : chatProperties.history().maxTokens();
        if (estimateTokens(summaryText, charsPerToken) > maxTokens) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "summary");
        }
        AiContextSnapshot latest = snapshotMapper.selectOne(new LambdaQueryWrapper<AiContextSnapshot>()
                .eq(AiContextSnapshot::getSessionId, sessionId)
                .orderByDesc(AiContextSnapshot::getVersionNo)
                .last("LIMIT 1"));
        int nextVersion = latest == null || latest.getVersionNo() == null ? 1 : latest.getVersionNo() + 1;
        AiContextSnapshot snapshot = converter.newContextSnapshot(sessionId, nextVersion, coveredThroughMessageId,
                summaryText, modelId == null ? 0L : modelId, modelName == null ? "" : modelName);
        snapshotMapper.insert(snapshot);
        AiSession patch = converter.toSessionActiveSnapshotPatch(sessionId, snapshot.getId());
        if (sessionMapper.updateById(patch) == 0) {
            throw new BusinessException(ErrorCode.SESSION_NOT_FOUND);
        }
        return snapshot;
    }

    @Override
    @Transactional(readOnly = true)
    public MessagePage listBySession(Long sessionId, Long beforeId, int size, int toolResultMaxBytes) {
        if (beforeId != null && beforeId <= 0) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "beforeId");
        }
        if (size <= 0) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "size");
        }
        int pageSize = Math.min(size, Constants.MAX_PAGE_SIZE);
        LambdaQueryWrapper<AiMessage> wrapper = new LambdaQueryWrapper<AiMessage>()
                .eq(AiMessage::getSessionId, sessionId);
        if (beforeId != null) {
            wrapper.lt(AiMessage::getId, beforeId);
        }
        wrapper.orderByDesc(AiMessage::getId).last("LIMIT " + (pageSize + 1));
        List<AiMessage> rows = new ArrayList<>(messageMapper.selectList(wrapper));
        boolean hasMore = rows.size() > pageSize;
        if (hasMore) {
            rows.removeLast();
        }
        Collections.reverse(rows);
        int maxToolBytes = toolResultMaxBytes <= 0 ? chatProperties.toolResultMaxBytes() : toolResultMaxBytes;
        List<MessageVO> list = rows.stream().map(row -> converter.toMessageVO(row, maxToolBytes)).toList();
        Long nextBeforeId = hasMore && !list.isEmpty() ? list.getFirst().id() : null;
        return new MessagePage(list, hasMore, nextBeforeId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MessageVO> replayByIdempotencyKey(Long sessionId, String clientMessageId, int toolResultMaxBytes) {
        if (sessionId == null || clientMessageId == null || clientMessageId.isBlank()) {
            return List.of();
        }
        AiMessage userMessage = findUserMessage(sessionId, clientMessageId);
        if (userMessage == null) {
            return List.of();
        }
        List<AiMessage> rows = messageMapper.selectList(new LambdaQueryWrapper<AiMessage>()
                .eq(AiMessage::getSessionId, sessionId)
                .ge(AiMessage::getId, userMessage.getId())
                .orderByAsc(AiMessage::getId));
        int maxToolBytes = toolResultMaxBytes <= 0 ? chatProperties.toolResultMaxBytes() : toolResultMaxBytes;
        List<MessageVO> result = new ArrayList<>();
        for (AiMessage row : rows) {
            if (!Objects.equals(row.getId(), userMessage.getId()) && row.getMessageType() == MessageType.USER_INPUT) {
                break;
            }
            result.add(converter.toMessageVO(row, maxToolBytes));
        }
        return List.copyOf(result);
    }

    @Override
    @Transactional
    public void touchLastMessageAt(Long sessionId, LocalDateTime messageTime) {
        if (sessionId == null) {
            return;
        }
        AiSession session = sessionMapper.selectById(sessionId);
        if (session == null) {
            return;
        }
        updateSessionLastMessage(sessionId, messageTime);
    }

    private AiMessage findUserMessage(Long sessionId, String clientMessageId) {
        return messageMapper.selectOne(new LambdaQueryWrapper<AiMessage>()
                .eq(AiMessage::getSessionId, sessionId)
                .eq(AiMessage::getClientMessageId, clientMessageId)
                .eq(AiMessage::getMessageType, MessageType.USER_INPUT)
                .orderByAsc(AiMessage::getId)
                .last("LIMIT 1"));
    }

    private void updateSessionLastMessage(Long sessionId, LocalDateTime time) {
        LocalDateTime messageTime = time == null ? LocalDateTime.now() : time;
        sessionMapper.updateById(converter.toSessionLastMessagePatch(sessionId, messageTime));
    }

    private String invalidationMessage(String reason, String skillName, int revision, Long versionId) {
        String key = switch (reason) {
            case "SKILL_DISABLED" -> "skill.invalidated.skill_disabled";
            case "SKILL_DELETED" -> "skill.invalidated.skill_deleted";
            case "AGENT_UNMOUNTED" -> "skill.invalidated.agent_unmounted";
            case "VERSION_EXPIRED" -> "skill.invalidated.version_expired";
            default -> "skill.invalidated.agent_unmounted";
        };
        Object version = revision > 0 ? revision : (versionId == null ? 0 : versionId);
        return messageSource.getMessage(key, new Object[]{skillName, version}, key,
                LocaleContextHolder.getLocale());
    }

    private String serializeToolCalls(List<ChatToolCall> toolCalls) {
        if (toolCalls == null || toolCalls.isEmpty()) {
            return "[]";
        }
        List<Map<String, Object>> list = new ArrayList<>(toolCalls.size());
        for (ChatToolCall call : toolCalls) {
            if (call == null) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", call.id() == null ? "" : call.id());
            item.put("name", call.name() == null ? "" : call.name());
            item.put("arguments", call.arguments() == null ? "" : call.arguments());
            list.add(item);
        }
        return list.isEmpty() ? "[]" : messageWriter.writeJson(list);
    }

    private static String truncateCodePoints(String value, int maxCodePoints) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        if (value.codePointCount(0, value.length()) <= maxCodePoints) {
            return value;
        }
        int end = value.offsetByCodePoints(0, maxCodePoints);
        return value.substring(0, end);
    }

    private static String truncateChars(String value, int maxChars) {
        if (value == null) {
            return "";
        }
        if (value.length() <= maxChars) {
            return value;
        }
        return value.substring(0, maxChars);
    }
}

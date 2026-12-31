package com.dayixia.ai.workspace.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.dayixia.ai.agent.api.enums.CompactionMode;
import com.dayixia.ai.agent.api.model.AgentCompactionConfig;
import com.dayixia.ai.runtime.context.SessionRuntimeContext;
import com.dayixia.ai.skill.api.model.SkillUseMeta;
import com.dayixia.ai.workspace.api.SessionSkillCatalog;
import com.dayixia.ai.workspace.api.enums.MessageStatus;
import com.dayixia.ai.workspace.api.enums.MessageType;
import com.dayixia.ai.workspace.api.enums.PlatformNoticeType;
import com.dayixia.ai.workspace.api.model.SkillReplayRequest;
import com.dayixia.ai.workspace.api.model.SkillReplayResult;
import com.dayixia.ai.workspace.converter.WorkspaceConverter;
import com.dayixia.ai.workspace.entity.AiContextSnapshot;
import com.dayixia.ai.workspace.entity.AiMessage;
import com.dayixia.ai.workspace.entity.AiSession;
import com.dayixia.ai.workspace.mapper.AiContextSnapshotMapper;
import com.dayixia.ai.workspace.mapper.AiMessageMapper;
import com.dayixia.ai.workspace.mapper.AiSessionMapper;
import com.dayixia.ai.workspace.support.Utf8Truncation;
import com.dayixia.ai.workspace.support.WorkspaceMessageCodec;
import com.dayixia.ai.workspace.support.WorkspaceMessageWriter;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.i18n.MessageHelper;
import com.dayixia.common.i18n.MessageKeys;
import com.dayixia.ai.runtime.config.ChatProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.compaction.ChatModelSummarizer;
import org.springframework.ai.session.compaction.CompactionBoundary;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 自定义框架会话仓储：把会话事件映射到消息记录，把活动视图投影为“快照摘要可选 + 真实消息”，
 * 并把压缩事件落为上下文快照。
 */
@Slf4j
@Repository
@RequiredArgsConstructor
public class AiMessageSessionRepository implements SessionRepository {

    private static final String MESSAGE_EVENT_PREFIX = "msg-";
    private static final Pattern MESSAGE_ID_PATTERN = Pattern.compile("^(?:msg-)?(\\d+)$");

    private final AiSessionMapper sessionMapper;
    private final AiMessageMapper messageMapper;
    private final AiContextSnapshotMapper snapshotMapper;
    private final WorkspaceConverter converter;
    private final WorkspaceMessageCodec messageCodec;
    private final WorkspaceMessageWriter messageWriter;
    private final ObjectProvider<SessionSkillCatalog> sessionSkillCatalogProvider;
    private final MessageHelper messageHelper;
    private final ChatProperties chatProperties;

    @Override
    public Session save(Session session) {
        if (session == null || session.id() == null) {
            return session;
        }
        AiSession row = findSessionRow(session.id());
        return row == null ? session : toFrameworkSession(row);
    }

    @Override
    public boolean saveIfAbsent(Session session) {
        if (session == null || session.id() == null) {
            return false;
        }
        return findSessionRow(session.id()) == null;
    }

    @Override
    public Session findById(String sessionId) {
        AiSession row = findSessionRow(sessionId);
        return row == null ? null : toFrameworkSession(row);
    }

    @Override
    public List<Session> findByMetadata(String name, String value) {
        return List.of();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String sessionId) {
        Long id = parseSessionId(sessionId);
        if (id == null) {
            return;
        }
        sessionMapper.deleteById(id);
    }

    @Override
    public int deleteExpiredSessions(Instant before) {
        return 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void appendEvent(SessionEvent event) {
        if (event == null) {
            throw new IllegalArgumentException("event must not be null");
        }
        Long sessionId = parseSessionId(event.getSessionId());
        AiSession session = sessionId == null ? null : sessionMapper.selectById(sessionId);
        if (session == null) {
            throw new IllegalArgumentException("Session not found: " + event.getSessionId());
        }
        if (!EventType.MESSAGE.equals(event.getType()) || !event.hasMessage()) {
            return;
        }
        LocalDateTime lastTime = insertEventMessages(sessionId, session, event);
        if (lastTime != null) {
            sessionMapper.increaseEventVersionAndLastMessageAt(sessionId, lastTime);
        } else {
            sessionMapper.increaseEventVersion(sessionId);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean appendEvents(String sessionId, List<SessionEvent> events, long expectedVersion) {
        Long id = parseSessionId(sessionId);
        if (id == null) {
            throw new IllegalArgumentException("Session not found: " + sessionId);
        }
        if (events == null || events.isEmpty()) {
            throw new IllegalArgumentException("events must not be empty");
        }
        AiSession session = sessionMapper.selectById(id);
        if (session == null) {
            throw new IllegalArgumentException("Session not found: " + sessionId);
        }
        for (SessionEvent event : events) {
            if (event == null || !sessionId.equals(event.getSessionId())) {
                throw new IllegalArgumentException("Event does not belong to session " + sessionId);
            }
        }
        int updated = sessionMapper.casIncreaseEventVersion(id, expectedVersion);
        if (updated == 0) {
            if (sessionMapper.selectById(id) == null) {
                throw new IllegalArgumentException("Session not found: " + sessionId);
            }
            return false;
        }
        SessionEvent boundaryEvent = null;
        for (SessionEvent event : events) {
            if (EventType.COMPACTION.equals(event.getType())) {
                boundaryEvent = event;
                break;
            }
        }
        if (boundaryEvent != null) {
            insertCompaction(id, events, boundaryEvent);
        }
        LocalDateTime lastTime = null;
        for (SessionEvent event : events) {
            if (EventType.COMPACTION.equals(event.getType())) {
                continue;
            }
            if (event.isSynthetic()) {
                continue;
            }
            if (EventType.MESSAGE.equals(event.getType()) && event.hasMessage()) {
                LocalDateTime time = insertEventMessages(id, session, event);
                if (time != null) {
                    lastTime = time;
                }
            }
        }
        if (lastTime != null) {
            sessionMapper.updateById(converter.toSessionLastMessagePatch(id, lastTime));
        }
        return true;
    }

    @Override
    public long getEventVersion(String sessionId) {
        AiSession row = findSessionRow(sessionId);
        if (row == null || row.getEventVersion() == null) {
            return 0L;
        }
        return row.getEventVersion();
    }

    @Override
    public List<SessionEvent> findEvents(String sessionId, EventFilter filter) {
        if (filter == null) {
            filter = EventFilter.all();
        }
        AiSession session = null;
        Long id = parseSessionId(sessionId);
        if (id != null) {
            session = sessionMapper.selectById(id);
        }
        if (session == null) {
            return List.of();
        }
        if (onlyCompactionBoundary(filter)) {
            return findCompactionBoundary(id, session, filter);
        }
        AiContextSnapshot snapshot = activeSnapshot(session);
        boolean activeView = filter.activeView();
        List<SessionEvent> events = new ArrayList<>();
        if (activeView && snapshot != null && snapshot.getCompactionMode() == CompactionMode.MODEL_SUMMARY
                && snapshot.getSummaryContent() != null && !snapshot.getSummaryContent().isBlank()) {
            events.add(summaryUserEvent(sessionId, snapshot));
            events.add(summaryAssistantEvent(sessionId, snapshot));
        }
        long coveredThrough = activeView && snapshot != null && snapshot.getCoveredThroughMessageId() != null
                ? snapshot.getCoveredThroughMessageId() : 0L;
        LambdaQueryWrapper<AiMessage> wrapper = new LambdaQueryWrapper<AiMessage>()
                .eq(AiMessage::getSessionId, id);
        if (activeView) {
            wrapper.gt(AiMessage::getId, coveredThrough);
        }
        wrapper.orderByAsc(AiMessage::getId);
        List<AiMessage> rows = messageMapper.selectList(wrapper);
        projectRows(sessionId, rows, events);
        return filter.apply(events);
    }

    @Override
    public List<SessionEvent> searchEvents(String sessionId, org.springframework.ai.session.EventQuery query) {
        return query.apply(findEvents(sessionId, EventFilter.all()));
    }

    private List<SessionEvent> findCompactionBoundary(Long sessionId, AiSession session, EventFilter filter) {
        AiContextSnapshot snapshot = activeSnapshot(session);
        if (snapshot == null) {
            return List.of();
        }
        SessionEvent boundary = SessionEvent.builder()
                .id("snap-" + snapshot.getId())
                .sessionId(String.valueOf(sessionId))
                .timestamp(toInstant(snapshot.getCreateTime()))
                .type(EventType.COMPACTION)
                .payload(CompactionBoundary.PAYLOAD_STRATEGY, "persisted")
                .build();
        return filter.apply(List.of(boundary));
    }

    private boolean onlyCompactionBoundary(EventFilter filter) {
        return filter.eventTypes() != null
                && filter.eventTypes().contains(EventType.COMPACTION)
                && !filter.eventTypes().contains(EventType.MESSAGE);
    }

    private void projectRows(String sessionId, List<AiMessage> rows, List<SessionEvent> events) {
        List<AssistantMessage.ToolCall> pendingCalls = null;
        List<AiMessage> toolGroup = new ArrayList<>();
        for (AiMessage row : rows) {
            MessageType type = row.getMessageType();
            if (type == MessageType.TOOL_RESULT) {
                if (pendingCalls != null && !pendingCalls.isEmpty()) {
                    toolGroup.add(row);
                    if (toolGroup.size() >= pendingCalls.size()) {
                        emitToolResponse(sessionId, pendingCalls, toolGroup, events);
                        toolGroup.clear();
                        pendingCalls = null;
                    }
                }
                continue;
            }
            if (pendingCalls != null) {
                if (!toolGroup.isEmpty()) {
                    emitToolResponse(sessionId, pendingCalls, toolGroup, events);
                    toolGroup.clear();
                }
                pendingCalls = null;
            }
            if (type == MessageType.USER_INPUT) {
                if (row.getStatus() == MessageStatus.SUCCESS) {
                    events.add(SessionEvent.builder()
                            .id(MESSAGE_EVENT_PREFIX + row.getId())
                            .sessionId(sessionId)
                            .timestamp(toInstant(row.getCreateTime()))
                            .message(new UserMessage(safe(row.getContent())))
                            .build());
                }
            } else if (type == MessageType.MODEL_OUTPUT) {
                if (row.getStatus() != MessageStatus.SUCCESS) {
                    continue;
                }
                List<AssistantMessage.ToolCall> toolCalls = toToolCalls(row);
                AssistantMessage assistant = AssistantMessage.builder()
                        .content(safe(row.getContent()))
                        .toolCalls(toolCalls)
                        .build();
                events.add(SessionEvent.builder()
                        .id(MESSAGE_EVENT_PREFIX + row.getId())
                        .sessionId(sessionId)
                        .timestamp(toInstant(row.getCreateTime()))
                        .message(assistant)
                        .build());
                pendingCalls = toolCalls.isEmpty() ? null : toolCalls;
            } else if (type == MessageType.PLATFORM_NOTICE) {
                if (row.getNoticeType() == PlatformNoticeType.SKILL_INVALIDATED
                        && row.getStatus() == MessageStatus.SUCCESS) {
                    events.add(SessionEvent.builder()
                            .id(MESSAGE_EVENT_PREFIX + row.getId())
                            .sessionId(sessionId)
                            .timestamp(toInstant(row.getCreateTime()))
                            .message(new SystemMessage(safe(row.getContent())))
                            .metadata(SessionEvent.METADATA_SYNTHETIC, true)
                            .build());
                }
            }
        }
        if (pendingCalls != null && !toolGroup.isEmpty()) {
            emitToolResponse(sessionId, pendingCalls, toolGroup, events);
        }
    }

    private void emitToolResponse(String sessionId, List<AssistantMessage.ToolCall> calls,
                                  List<AiMessage> rows, List<SessionEvent> events) {
        Map<String, AiMessage> byCallId = new LinkedHashMap<>();
        for (AiMessage row : rows) {
            if (row.getStatus() == MessageStatus.SUCCESS && row.getToolCallId() != null) {
                byCallId.putIfAbsent(row.getToolCallId(), row);
            }
        }
        List<ToolResponseMessage.ToolResponse> responses = new ArrayList<>();
        AiMessage firstRow = null;
        for (AssistantMessage.ToolCall call : calls) {
            AiMessage row = byCallId.get(call.id());
            if (row == null) {
                continue;
            }
            if (firstRow == null) {
                firstRow = row;
            }
            responses.add(new ToolResponseMessage.ToolResponse(call.id(), call.name(), replayToolContent(row)));
        }
        if (responses.isEmpty() || firstRow == null) {
            return;
        }
        events.add(SessionEvent.builder()
                .id(MESSAGE_EVENT_PREFIX + firstRow.getId())
                .sessionId(sessionId)
                .timestamp(toInstant(firstRow.getCreateTime()))
                .message(ToolResponseMessage.builder().responses(responses).build())
                .build());
    }

    private String replayToolContent(AiMessage row) {
        if (row.getSkillVersionId() != null && row.getSkillVersionId() > 0) {
            SkillReplayRequest request = new SkillReplayRequest(row.getSkillId(), row.getSkillName(),
                    row.getSkillVersionId(), row.getSkillRevision(), row.getSkillDigest(), row.getSkillPath());
            List<String> mounted = SessionRuntimeContext.current()
                    .map(SessionRuntimeContext.Context::mountedSkillNames)
                    .orElse(List.of());
            try {
                SkillReplayResult result = sessionSkillCatalogProvider.getObject()
                        .reloadForReplay(request, mounted);
                if (result != null && result.content() != null) {
                    return result.content();
                }
            } catch (RuntimeException e) {
                log.warn("Skill replay reload failed skillId={} versionId={}",
                        row.getSkillId(), row.getSkillVersionId(), e);
            }
            String name = row.getSkillName() == null ? "" : row.getSkillName();
            int revision = row.getSkillRevision() == null ? 0 : row.getSkillRevision();
            String message = messageHelper.get(MessageKeys.SKILL_REPLAY_UNAVAILABLE, name, revision);
            return "[skill content unavailable: " + message + "]";
        }
        return Utf8Truncation.truncate(row.getContent(), chatProperties.toolResultMaxBytes()).content();
    }

    private LocalDateTime insertEventMessages(Long sessionId, AiSession session, SessionEvent event) {
        Message message = event.getMessage();
        if (message == null) {
            return null;
        }
        SessionRuntimeContext.Context runtime = SessionRuntimeContext.current().orElse(null);
        switch (message.getMessageType()) {
            case USER -> {
                String content = safe(message.getText());
                String clientMessageId = runtime == null || runtime.clientMessageId() == null
                        || runtime.clientMessageId().isBlank()
                        ? UUID.randomUUID().toString() : runtime.clientMessageId();
                AiMessage row = converter.newMessage(sessionId, MessageType.USER_INPUT);
                converter.applyUserInput(row, content, clientMessageId);
                messageMapper.insert(row);
                if (runtime != null) {
                    runtime.setUserMessageId(row.getId());
                }
                updateAutoTitle(sessionId, session, content, messageTime(row));
                return messageTime(row);
            }
            case ASSISTANT -> {
                AssistantMessage assistant = (AssistantMessage) message;
                AiMessage row = converter.newMessage(sessionId, MessageType.MODEL_OUTPUT);
                converter.applyModelOutput(row, safe(assistant.getText()),
                        serializeToolCalls(assistant.getToolCalls()),
                        runtime == null ? 0 : runtime.completionTokens(),
                        runtime == null ? 0L : runtime.agentId(),
                        runtime == null ? "" : runtime.agentName(),
                        runtime == null ? 0L : runtime.modelId(),
                        runtime == null ? "" : runtime.modelName());
                messageMapper.insert(row);
                return messageTime(row);
            }
            case TOOL -> {
                ToolResponseMessage toolResponse = (ToolResponseMessage) message;
                LocalDateTime lastTime = null;
                for (ToolResponseMessage.ToolResponse response : toolResponse.getResponses()) {
                    AiMessage row = converter.newMessage(sessionId, MessageType.TOOL_RESULT);
                    String content = Utf8Truncation.truncate(safe(response.responseData()),
                            chatProperties.toolResultMaxBytes()).content();
                    converter.applyToolResult(row, content, safe(response.id()), safe(response.name()),
                            runtime == null ? 0L : runtime.agentId(),
                            runtime == null ? "" : runtime.agentName(),
                            runtime == null ? 0L : runtime.modelId(),
                            runtime == null ? "" : runtime.modelName());
                    SkillUseMeta skillUse = runtime == null ? null : runtime.skillUse(response.id());
                    if (skillUse != null) {
                        converter.applySkillUse(row, skillUse);
                    }
                    messageMapper.insert(row);
                    lastTime = messageTime(row);
                }
                return lastTime;
            }
            case SYSTEM -> throw new IllegalArgumentException("Storing a SystemMessage in session is disabled");
            default -> {
                return null;
            }
        }
    }

    private void updateAutoTitle(Long sessionId, AiSession session, String content, LocalDateTime messageTime) {
        if (session == null || !SessionServiceImpl.DEFAULT_TITLE.equals(session.getTitle()) || content.isBlank()) {
            return;
        }
        String title = SessionServiceImpl.truncateCodePoints(content, chatProperties.titleMaxCodePoints());
        sessionMapper.updateById(converter.toSessionLastMessageAndTitlePatch(sessionId, messageTime, title));
    }

    private void insertCompaction(Long sessionId, List<SessionEvent> events, SessionEvent boundaryEvent) {
        CompactionBoundary boundary = CompactionBoundary.from(boundaryEvent);
        AiContextSnapshot previous = snapshotMapper.selectLatestBySessionId(sessionId);
        SessionRuntimeContext.Context runtime = SessionRuntimeContext.current().orElse(null);
        AgentCompactionConfig config = runtime == null ? null : runtime.compactionConfig();
        String summaryText = "";
        for (SessionEvent event : events) {
            if (event == boundaryEvent) {
                continue;
            }
            if (event.isSynthetic() && event.hasMessage()
                    && event.getMessageType() == org.springframework.ai.chat.messages.MessageType.ASSISTANT) {
                summaryText = safe(event.getMessage().getText());
                break;
            }
        }
        CompactionMode mode;
        if (config != null && config.compactionMode() != null) {
            mode = config.compactionMode();
        } else {
            mode = summaryText.isBlank() ? CompactionMode.WINDOW : CompactionMode.MODEL_SUMMARY;
        }
        long coveredThrough = computeCoveredThrough(sessionId, boundary.preservedEventIds());
        String summary;
        long modelId;
        String modelName;
        if (mode == CompactionMode.WINDOW) {
            summary = "";
            modelId = 0L;
            modelName = "";
        } else {
            summary = !summaryText.isBlank() ? summaryText
                    : (previous == null ? "" : safe(previous.getSummaryContent()));
            modelId = runtime != null && runtime.modelId() != null ? runtime.modelId() : 0L;
            modelName = runtime == null ? "" : runtime.modelName();
        }
        Integer versionNo = previous == null || previous.getVersionNo() == null
                ? 1 : previous.getVersionNo() + 1;
        AiContextSnapshot snapshot = new AiContextSnapshot();
        snapshot.setSessionId(sessionId);
        snapshot.setVersionNo(versionNo);
        snapshot.setCoveredThroughMessageId(coveredThrough);
        snapshot.setSummaryContent(summary);
        snapshot.setModelId(modelId);
        snapshot.setModelName(modelName);
        snapshot.setCompactionMode(mode);
        snapshot.setTriggerType(config != null && config.triggerType() != null
                ? config.triggerType().name()
                : (config == null ? "" : ""));
        snapshot.setTriggerValue(config == null ? 0 : config.triggerValue());
        snapshot.setWindowSize(config == null ? 0 : config.windowSize());
        snapshotMapper.insert(snapshot);
        sessionMapper.updateActiveContextSnapshot(sessionId, snapshot.getId());
    }

    private long computeCoveredThrough(Long sessionId, List<String> preservedEventIds) {
        long minMessageId = Long.MAX_VALUE;
        for (String eventId : preservedEventIds) {
            if (eventId == null) {
                continue;
            }
            Matcher matcher = MESSAGE_ID_PATTERN.matcher(eventId);
            if (matcher.matches()) {
                try {
                    long parsed = Long.parseLong(matcher.group(1));
                    if (parsed > 0 && parsed < minMessageId) {
                        minMessageId = parsed;
                    }
                } catch (NumberFormatException ignored) {
                    // 忽略无法解析的事件 ID
                }
            }
        }
        if (minMessageId != Long.MAX_VALUE) {
            return Math.max(0L, minMessageId - 1);
        }
        AiMessage latest = messageMapper.selectOne(new LambdaQueryWrapper<AiMessage>()
                .eq(AiMessage::getSessionId, sessionId)
                .orderByDesc(AiMessage::getId)
                .last("LIMIT 1"));
        return latest == null || latest.getId() == null ? 0L : latest.getId();
    }

    private String serializeToolCalls(List<AssistantMessage.ToolCall> toolCalls) {
        if (toolCalls == null || toolCalls.isEmpty()) {
            return "[]";
        }
        List<Map<String, Object>> list = new ArrayList<>(toolCalls.size());
        for (AssistantMessage.ToolCall call : toolCalls) {
            if (call == null) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", safe(call.id()));
            item.put("name", safe(call.name()));
            item.put("arguments", safe(call.arguments()));
            list.add(item);
        }
        return list.isEmpty() ? "[]" : messageWriter.writeJson(list);
    }

    private List<AssistantMessage.ToolCall> toToolCalls(AiMessage row) {
        return messageCodec.parseToolCalls(row.getToolCalls()).stream()
                .map(call -> new AssistantMessage.ToolCall(safe(call.id()), "function",
                        safe(call.name()), safe(call.arguments())))
                .toList();
    }

    private SessionEvent summaryUserEvent(String sessionId, AiContextSnapshot snapshot) {
        return syntheticMessageEvent(sessionId, snapshot, "snap-" + snapshot.getId() + "-user",
                new UserMessage(ChatModelSummarizer.DEFAULT_SHADOW_PROMPT));
    }

    private SessionEvent summaryAssistantEvent(String sessionId, AiContextSnapshot snapshot) {
        return syntheticMessageEvent(sessionId, snapshot, "snap-" + snapshot.getId() + "-assistant",
                new AssistantMessage(safe(snapshot.getSummaryContent())));
    }

    private SessionEvent syntheticMessageEvent(String sessionId, AiContextSnapshot snapshot, String id,
                                               Message message) {
        return SessionEvent.builder()
                .id(id)
                .sessionId(sessionId)
                .timestamp(toInstant(snapshot.getCreateTime()))
                .message(message)
                .metadata(SessionEvent.METADATA_SYNTHETIC, true)
                .metadata(SessionEvent.METADATA_COMPACTION_ID, "snap-" + snapshot.getId())
                .build();
    }

    private AiContextSnapshot activeSnapshot(AiSession session) {
        Long snapshotId = session.getActiveContextSnapshotId();
        if (snapshotId == null || snapshotId <= 0) {
            return null;
        }
        AiContextSnapshot snapshot = snapshotMapper.selectById(snapshotId);
        if (snapshot == null || !Objects.equals(snapshot.getSessionId(), session.getId())) {
            return null;
        }
        return snapshot;
    }

    private AiSession findSessionRow(String sessionId) {
        Long id = parseSessionId(sessionId);
        return id == null ? null : sessionMapper.selectById(id);
    }

    private static Long parseSessionId(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return null;
        }
        try {
            long parsed = Long.parseLong(sessionId.trim());
            return parsed > 0 ? parsed : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Session toFrameworkSession(AiSession row) {
        return Session.builder()
                .id(String.valueOf(row.getId()))
                .createdAt(toInstant(row.getCreateTime()))
                .expiresAt(null)
                .build();
    }

    private static Instant toInstant(LocalDateTime time) {
        return time == null ? Instant.now() : time.atZone(ZoneId.systemDefault()).toInstant();
    }

    private static LocalDateTime messageTime(AiMessage row) {
        return row.getCreateTime() == null ? LocalDateTime.now() : row.getCreateTime();
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}

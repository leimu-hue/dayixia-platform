package com.dayixia.ai.workspace.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.dayixia.ai.agent.api.enums.CompactionMode;
import com.dayixia.ai.agent.api.enums.CompactionTriggerType;
import com.dayixia.ai.agent.api.model.AgentCompactionConfig;
import com.dayixia.ai.runtime.config.ChatProperties;
import com.dayixia.ai.runtime.context.RuntimeStepCollector;
import com.dayixia.ai.runtime.context.SessionRuntimeContext;
import com.dayixia.ai.skill.api.model.SkillUseMeta;
import com.dayixia.ai.workspace.api.SessionSkillCatalog;
import com.dayixia.ai.workspace.api.enums.MessageStatus;
import com.dayixia.ai.workspace.api.enums.MessageType;
import com.dayixia.ai.workspace.api.enums.PlatformNoticeType;
import com.dayixia.ai.workspace.api.model.SkillReplayResult;
import com.dayixia.ai.workspace.converter.WorkspaceConverter;
import com.dayixia.ai.workspace.converter.WorkspaceConverterImpl;
import com.dayixia.ai.workspace.entity.AiContextSnapshot;
import com.dayixia.ai.workspace.entity.AiMessage;
import com.dayixia.ai.workspace.entity.AiSession;
import com.dayixia.ai.workspace.mapper.AiContextSnapshotMapper;
import com.dayixia.ai.workspace.mapper.AiMessageMapper;
import com.dayixia.ai.workspace.mapper.AiSessionMapper;
import com.dayixia.ai.workspace.support.WorkspaceMessageCodec;
import com.dayixia.ai.workspace.support.WorkspaceMessageWriter;
import com.dayixia.common.i18n.MessageHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.compaction.CompactionBoundary;
import org.springframework.beans.factory.ObjectProvider;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 消息会话仓储测试：事件投影、工具结果分组、压缩快照写入与 CAS。
 */
@ExtendWith(MockitoExtension.class)
class AiMessageSessionRepositoryTest {

    @Mock
    private AiSessionMapper sessionMapper;
    @Mock
    private AiMessageMapper messageMapper;
    @Mock
    private AiContextSnapshotMapper snapshotMapper;
    @Mock
    private ObjectProvider<SessionSkillCatalog> sessionSkillCatalogProvider;
    @Mock
    private SessionSkillCatalog sessionSkillCatalog;
    @Mock
    private MessageHelper messageHelper;

    private ObjectMapper objectMapper;
    private AiMessageSessionRepository repository;

    @BeforeEach
    void setUp() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "test"),
                AiSession.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "test"),
                AiMessage.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "test"),
                AiContextSnapshot.class);
        objectMapper = JsonMapper.builder().build();
        WorkspaceMessageCodec codec = new WorkspaceMessageCodec(objectMapper);
        WorkspaceMessageWriter writer = new WorkspaceMessageWriter(objectMapper);
        WorkspaceConverter converter = new WorkspaceConverterImpl(codec);
        repository = new AiMessageSessionRepository(sessionMapper, messageMapper, snapshotMapper, converter, codec,
                writer, sessionSkillCatalogProvider, messageHelper, ChatProperties.defaults());
    }

    @Test
    void activeViewProjectsSummaryToolGroupAndSkillNotice() {
        AiSession session = session(1L, 2L);
        when(sessionMapper.selectById(1L)).thenReturn(session);
        AiContextSnapshot snapshot = snapshot(2L, 1L, 1, 10L, CompactionMode.MODEL_SUMMARY, "summary text");
        when(snapshotMapper.selectById(2L)).thenReturn(snapshot);
        List<AiMessage> rows = List.of(
                message(11L, MessageType.USER_INPUT, MessageStatus.SUCCESS, "hello"),
                messageWithToolCalls(12L, "[{\"id\":\"c1\",\"name\":\"read_file\",\"arguments\":\"{}\"},"
                        + "{\"id\":\"c2\",\"name\":\"read_file\",\"arguments\":\"{}\"}]"),
                toolResult(13L, "c1", "r1", 0L, ""),
                toolResult(14L, "c2", "r2", 0L, ""),
                notice(15L, PlatformNoticeType.SKILL_INVALIDATED, MessageStatus.SUCCESS, "skill notice"),
                message(16L, MessageType.MODEL_OUTPUT, MessageStatus.FAILED, "failed output"));
        when(messageMapper.selectList(any())).thenReturn(rows);

        List<SessionEvent> events = repository.findEvents("1", EventFilter.active());

        assertThat(events).hasSize(6);
        assertThat(events.get(0).isSynthetic()).isTrue();
        assertThat(events.get(0).getMessage()).isInstanceOf(UserMessage.class);
        assertThat(events.get(1).isSynthetic()).isTrue();
        assertThat(events.get(1).getMessage().getText()).isEqualTo("summary text");
        assertThat(events.get(2).getMessageType())
                .isEqualTo(org.springframework.ai.chat.messages.MessageType.USER);
        assertThat(events.get(3).getMessage()).isInstanceOf(AssistantMessage.class);
        assertThat(events.get(4).getMessage()).isInstanceOf(ToolResponseMessage.class);
        ToolResponseMessage toolResponse = (ToolResponseMessage) events.get(4).getMessage();
        assertThat(toolResponse.getResponses()).extracting(ToolResponseMessage.ToolResponse::id)
                .containsExactly("c1", "c2");
        assertThat(toolResponse.getResponses()).extracting(ToolResponseMessage.ToolResponse::responseData)
                .containsExactly("r1", "r2");
        assertThat(events.get(5).getMessageType())
                .isEqualTo(org.springframework.ai.chat.messages.MessageType.SYSTEM);
        assertThat(events.get(5).getMessage().getText()).isEqualTo("skill notice");
    }

    @Test
    void windowSnapshotDoesNotSynthesizeSummaryEvents() {
        AiSession session = session(1L, 2L);
        when(sessionMapper.selectById(1L)).thenReturn(session);
        AiContextSnapshot snapshot = snapshot(2L, 1L, 1, 10L, CompactionMode.WINDOW, "");
        when(snapshotMapper.selectById(2L)).thenReturn(snapshot);
        when(messageMapper.selectList(any())).thenReturn(List.of(
                message(11L, MessageType.USER_INPUT, MessageStatus.SUCCESS, "hello")));

        List<SessionEvent> events = repository.findEvents("1", EventFilter.active());

        assertThat(events).hasSize(1);
        assertThat(events.get(0).isSynthetic()).isFalse();
        assertThat(events.get(0).getMessageType())
                .isEqualTo(org.springframework.ai.chat.messages.MessageType.USER);
    }

    @Test
    void compactionBatchWritesWindowSnapshotAndSkipsMessageRows() {
        AiSession session = session(1L, 2L);
        when(sessionMapper.selectById(1L)).thenReturn(session);
        when(sessionMapper.casIncreaseEventVersion(1L, 0L)).thenReturn(1);
        when(snapshotMapper.selectLatestBySessionId(1L)).thenReturn(null);
        when(snapshotMapper.insert(any(AiContextSnapshot.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, AiContextSnapshot.class).setId(99L);
            return 1;
        });
        SessionEvent boundary = boundary(List.of("msg-15"));

        boolean appended = repository.appendEvents("1", List.of(boundary), 0L);

        assertThat(appended).isTrue();
        ArgumentCaptor<AiContextSnapshot> captor = ArgumentCaptor.forClass(AiContextSnapshot.class);
        verify(snapshotMapper).insert(captor.capture());
        AiContextSnapshot written = captor.getValue();
        assertThat(written.getSessionId()).isEqualTo(1L);
        assertThat(written.getVersionNo()).isEqualTo(1);
        assertThat(written.getCoveredThroughMessageId()).isEqualTo(14L);
        assertThat(written.getSummaryContent()).isEmpty();
        assertThat(written.getCompactionMode()).isEqualTo(CompactionMode.WINDOW);
        assertThat(written.getModelId()).isZero();
        assertThat(written.getModelName()).isEmpty();
        assertThat(written.getTriggerType()).isEmpty();
        assertThat(written.getTriggerValue()).isZero();
        assertThat(written.getWindowSize()).isZero();
        verify(sessionMapper).updateActiveContextSnapshot(1L, 99L);
        verify(messageMapper, never()).insert(any(AiMessage.class));
    }

    @Test
    void compactionBatchWithSummaryUsesRuntimeConfigAndPreviousVersion() {
        when(sessionMapper.selectById(1L)).thenReturn(session(1L, 2L));
        when(sessionMapper.casIncreaseEventVersion(1L, 3L)).thenReturn(1);
        AiContextSnapshot previous = snapshot(2L, 1L, 2, 5L, CompactionMode.WINDOW, "");
        when(snapshotMapper.selectLatestBySessionId(1L)).thenReturn(previous);
        when(snapshotMapper.insert(any(AiContextSnapshot.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, AiContextSnapshot.class).setId(100L);
            return 1;
        });
        SessionEvent boundary = boundary(List.of("msg-20", "msg-19"));
        SessionEvent summary = SessionEvent.builder()
                .id("summary-1")
                .sessionId("1")
                .message(new AssistantMessage("new summary"))
                .metadata(SessionEvent.METADATA_SYNTHETIC, true)
                .build();
        AgentCompactionConfig config = new AgentCompactionConfig(CompactionTriggerType.CONTEXT_PERCENT, 80,
                CompactionMode.MODEL_SUMMARY, 40, "prompt");
        SessionRuntimeContext.Context context = new SessionRuntimeContext.Context(1L, 2L, 3L, "agent", 7L,
                "model-x", List.of(), System.nanoTime() + 10_000_000_000L, new RuntimeStepCollector(), config);

        boolean appended = SessionRuntimeContext.call(context,
                () -> repository.appendEvents("1", List.of(boundary, summary), 3L));

        assertThat(appended).isTrue();
        ArgumentCaptor<AiContextSnapshot> captor = ArgumentCaptor.forClass(AiContextSnapshot.class);
        verify(snapshotMapper).insert(captor.capture());
        AiContextSnapshot written = captor.getValue();
        assertThat(written.getVersionNo()).isEqualTo(3);
        assertThat(written.getCoveredThroughMessageId()).isEqualTo(18L);
        assertThat(written.getSummaryContent()).isEqualTo("new summary");
        assertThat(written.getCompactionMode()).isEqualTo(CompactionMode.MODEL_SUMMARY);
        assertThat(written.getModelId()).isEqualTo(7L);
        assertThat(written.getModelName()).isEqualTo("model-x");
        assertThat(written.getTriggerType()).isEqualTo("CONTEXT_PERCENT");
        assertThat(written.getTriggerValue()).isEqualTo(80);
        assertThat(written.getWindowSize()).isEqualTo(40);
        verify(sessionMapper).updateActiveContextSnapshot(1L, 100L);
        verify(messageMapper, never()).insert(any(AiMessage.class));
    }

    @Test
    void pinnedOldEventDoesNotMoveCoveredBoundary() {
        when(sessionMapper.selectById(1L)).thenReturn(session(1L, 2L));
        when(sessionMapper.casIncreaseEventVersion(1L, 0L)).thenReturn(1);
        when(snapshotMapper.selectLatestBySessionId(1L)).thenReturn(null);
        when(snapshotMapper.insert(any(AiContextSnapshot.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, AiContextSnapshot.class).setId(101L);
            return 1;
        });

        boolean appended = repository.appendEvents("1",
                List.of(boundary(List.of("msg-12"), List.of("msg-20"))), 0L);

        assertThat(appended).isTrue();
        ArgumentCaptor<AiContextSnapshot> captor = ArgumentCaptor.forClass(AiContextSnapshot.class);
        verify(snapshotMapper).insert(captor.capture());
        assertThat(captor.getValue().getCoveredThroughMessageId()).isEqualTo(19L);
    }

    @Test
    void compactionCasConflictReturnsFalseWithoutWrites() {
        when(sessionMapper.selectById(1L)).thenReturn(session(1L, 2L));
        when(sessionMapper.casIncreaseEventVersion(1L, 0L)).thenReturn(0);

        boolean appended = repository.appendEvents("1", List.of(boundary(List.of("msg-15"))), 0L);

        assertThat(appended).isFalse();
        verify(messageMapper, never()).insert(any(AiMessage.class));
        verify(snapshotMapper, never()).insert(any(AiContextSnapshot.class));
        verify(sessionMapper, never()).updateActiveContextSnapshot(anyLong(), anyLong());
    }

    @Test
    void appendUserEventWritesIdempotencyKeyFromContextTracksMessageIdAndAutoTitle() {
        AiSession session = session(1L, 0L);
        session.setTitle("新会话");
        when(sessionMapper.selectById(1L)).thenReturn(session);
        when(messageMapper.insert(any(AiMessage.class))).thenAnswer(invocation -> {
            AiMessage row = invocation.getArgument(0);
            row.setId(101L);
            return 1;
        });
        SessionRuntimeContext.Context context = new SessionRuntimeContext.Context(1L, 2L, 3L, "agent", 7L,
                "model", List.of(), System.nanoTime() + 10_000_000_000L, new RuntimeStepCollector(),
                AgentCompactionConfig.defaultConfig());
        context.setClientMessageId("client-1");
        SessionEvent event = SessionEvent.builder()
                .id("user-1")
                .sessionId("1")
                .message(new UserMessage("你好"))
                .build();

        SessionRuntimeContext.run(context, () -> repository.appendEvent(event));

        ArgumentCaptor<AiMessage> messageCaptor = ArgumentCaptor.forClass(AiMessage.class);
        verify(messageMapper).insert(messageCaptor.capture());
        AiMessage row = messageCaptor.getValue();
        assertThat(row.getMessageType()).isEqualTo(MessageType.USER_INPUT);
        assertThat(row.getContent()).isEqualTo("你好");
        assertThat(row.getClientMessageId()).isEqualTo("client-1");
        assertThat(context.userMessageId()).isEqualTo(101L);
        ArgumentCaptor<AiSession> sessionCaptor = ArgumentCaptor.forClass(AiSession.class);
        verify(sessionMapper).updateById(sessionCaptor.capture());
        assertThat(sessionCaptor.getValue().getTitle()).isEqualTo("你好");
        verify(sessionMapper).increaseEventVersionAndLastMessageAt(eqLong(1L), any(LocalDateTime.class));
    }

    @Test
    void appendAssistantEventFillsTokenAndAgentModelSnapshotFromRuntimeContext() {
        when(sessionMapper.selectById(1L)).thenReturn(session(1L, 0L));
        SessionRuntimeContext.Context context = new SessionRuntimeContext.Context(1L, 2L, 3L, "agent-a", 7L,
                "model-x", List.of(), System.nanoTime() + 10_000_000_000L, new RuntimeStepCollector(),
                AgentCompactionConfig.defaultConfig());
        context.setCompletionTokens(9);
        SessionEvent event = SessionEvent.builder()
                .id("assistant-1")
                .sessionId("1")
                .message(AssistantMessage.builder()
                        .content("reply")
                        .toolCalls(List.of(new AssistantMessage.ToolCall("c1", "function", "read_file", "{}")))
                        .build())
                .build();

        SessionRuntimeContext.run(context, () -> repository.appendEvent(event));

        ArgumentCaptor<AiMessage> captor = ArgumentCaptor.forClass(AiMessage.class);
        verify(messageMapper).insert(captor.capture());
        AiMessage row = captor.getValue();
        assertThat(row.getMessageType()).isEqualTo(MessageType.MODEL_OUTPUT);
        assertThat(row.getContent()).isEqualTo("reply");
        assertThat(row.getToolCalls()).contains("\"id\":\"c1\"").contains("\"name\":\"read_file\"");
        assertThat(row.getTokenCount()).isEqualTo(9);
        assertThat(row.getAgentId()).isEqualTo(3L);
        assertThat(row.getAgentName()).isEqualTo("agent-a");
        assertThat(row.getModelId()).isEqualTo(7L);
        assertThat(row.getModelName()).isEqualTo("model-x");
        verify(sessionMapper).increaseEventVersionAndLastMessageAt(eqLong(1L), any(LocalDateTime.class));
    }

    @Test
    void appendToolResponseWritesOneRowPerResponseWithSkillMetaAndTruncation() {
        when(sessionMapper.selectById(1L)).thenReturn(session(1L, 0L));
        SessionRuntimeContext.Context context = new SessionRuntimeContext.Context(1L, 2L, 3L, "agent-a", 7L,
                "model-x", List.of(), System.nanoTime() + 10_000_000_000L, new RuntimeStepCollector(),
                AgentCompactionConfig.defaultConfig());
        SkillUseMeta meta = new SkillUseMeta(5L, "demo-skill", 6L, 2, "digest", "");
        context.registerSkillUse("c1", meta);
        String longText = "a".repeat(20000);
        SessionEvent event = SessionEvent.builder()
                .id("tool-1")
                .sessionId("1")
                .message(ToolResponseMessage.builder()
                        .responses(List.of(
                                new ToolResponseMessage.ToolResponse("c1", "skill", longText),
                                new ToolResponseMessage.ToolResponse("c2", "read_file", "plain")))
                        .build())
                .build();

        SessionRuntimeContext.run(context, () -> repository.appendEvent(event));

        ArgumentCaptor<AiMessage> captor = ArgumentCaptor.forClass(AiMessage.class);
        verify(messageMapper, org.mockito.Mockito.times(2)).insert(captor.capture());
        List<AiMessage> rows = captor.getAllValues();
        assertThat(rows.get(0).getMessageType()).isEqualTo(MessageType.TOOL_RESULT);
        assertThat(rows.get(0).getToolCallId()).isEqualTo("c1");
        assertThat(rows.get(0).getContent()).endsWith("\n[truncated]");
        assertThat(rows.get(0).getContent().getBytes(java.nio.charset.StandardCharsets.UTF_8).length)
                .isLessThanOrEqualTo(16384);
        assertThat(rows.get(0).getSkillId()).isEqualTo(5L);
        assertThat(rows.get(0).getSkillName()).isEqualTo("demo-skill");
        assertThat(rows.get(0).getSkillVersionId()).isEqualTo(6L);
        assertThat(rows.get(0).getSkillRevision()).isEqualTo(2);
        assertThat(rows.get(1).getToolCallId()).isEqualTo("c2");
        assertThat(rows.get(1).getSkillId()).isZero();
        verify(sessionMapper).increaseEventVersionAndLastMessageAt(eqLong(1L), any(LocalDateTime.class));
    }

    @Test
    void skillReplayReloadsFullContentWithoutTruncation() {
        when(sessionMapper.selectById(1L)).thenReturn(session(1L, 0L));
        when(messageMapper.selectList(any())).thenReturn(List.of(
                messageWithToolCalls(11L, "[{\"id\":\"c1\",\"name\":\"skill\",\"arguments\":\"{}\"}]"),
                skillToolResult(12L, "c1", "skill", 1L, "demo-skill", 9L, "tiny stored")));
        String fullContent = "x".repeat(32768);
        when(sessionSkillCatalogProvider.getObject()).thenReturn(sessionSkillCatalog);
        when(sessionSkillCatalog.reloadForReplay(any(), any())).thenReturn(new SkillReplayResult(fullContent));
        SessionRuntimeContext.Context context = new SessionRuntimeContext.Context(1L, 2L, 3L, "agent", 7L,
                "model", List.of("demo-skill"), System.nanoTime() + 10_000_000_000L, new RuntimeStepCollector(),
                AgentCompactionConfig.defaultConfig());

        List<SessionEvent> events = SessionRuntimeContext.call(context,
                () -> repository.findEvents("1", EventFilter.active()));

        assertThat(events).hasSize(2);
        ToolResponseMessage response = (ToolResponseMessage) events.get(1).getMessage();
        assertThat(response.getResponses()).hasSize(1);
        assertThat(response.getResponses().get(0).responseData()).isEqualTo(fullContent);
    }

    private AiSession session(Long id, Long activeSnapshotId) {
        AiSession session = new AiSession();
        session.setId(id);
        session.setActiveContextSnapshotId(activeSnapshotId);
        session.setEventVersion(0L);
        session.setCreateTime(LocalDateTime.of(2026, 12, 20, 10, 0));
        return session;
    }

    private AiContextSnapshot snapshot(Long id, Long sessionId, int versionNo, long coveredThrough,
                                       CompactionMode mode, String summary) {
        AiContextSnapshot snapshot = new AiContextSnapshot();
        snapshot.setId(id);
        snapshot.setSessionId(sessionId);
        snapshot.setVersionNo(versionNo);
        snapshot.setCoveredThroughMessageId(coveredThrough);
        snapshot.setCompactionMode(mode);
        snapshot.setSummaryContent(summary);
        snapshot.setCreateTime(LocalDateTime.of(2026, 12, 20, 10, 0));
        return snapshot;
    }

    private AiMessage message(Long id, MessageType type, MessageStatus status, String content) {
        AiMessage message = new AiMessage();
        message.setId(id);
        message.setSessionId(1L);
        message.setMessageType(type);
        message.setStatus(status);
        message.setContent(content);
        message.setToolCalls("[]");
        message.setCreateTime(LocalDateTime.of(2026, 12, 20, 10, 0).plusSeconds(id));
        return message;
    }

    private AiMessage messageWithToolCalls(Long id, String toolCalls) {
        AiMessage message = message(id, MessageType.MODEL_OUTPUT, MessageStatus.SUCCESS, "");
        message.setToolCalls(toolCalls);
        return message;
    }

    private AiMessage toolResult(Long id, String callId, String content, Long skillVersionId, String skillName) {
        AiMessage message = message(id, MessageType.TOOL_RESULT, MessageStatus.SUCCESS, content);
        message.setToolCallId(callId);
        message.setToolName("read_file");
        message.setSkillVersionId(skillVersionId);
        message.setSkillId(skillVersionId > 0 ? 1L : 0L);
        message.setSkillName(skillName);
        return message;
    }

    private AiMessage skillToolResult(Long id, String callId, String toolName, Long skillId, String skillName,
                                      Long versionId, String content) {
        AiMessage message = toolResult(id, callId, content, versionId, skillName);
        message.setToolName(toolName);
        message.setSkillId(skillId);
        message.setSkillRevision(2);
        message.setSkillDigest("digest");
        message.setSkillPath("");
        return message;
    }

    private AiMessage notice(Long id, PlatformNoticeType type, MessageStatus status, String content) {
        AiMessage message = message(id, MessageType.PLATFORM_NOTICE, status, content);
        message.setNoticeType(type);
        return message;
    }

    private SessionEvent boundary(List<String> preservedIds) {
        return boundary(List.of(), preservedIds);
    }

    private SessionEvent boundary(List<String> pinnedIds, List<String> preservedIds) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put(CompactionBoundary.PAYLOAD_PINNED, new ArrayList<>(pinnedIds));
        payload.put(CompactionBoundary.PAYLOAD_SUMMARY, new ArrayList<>());
        payload.put(CompactionBoundary.PAYLOAD_PRESERVED, new ArrayList<>(preservedIds));
        payload.put(CompactionBoundary.PAYLOAD_COVERED_COUNT, 5);
        payload.put(CompactionBoundary.PAYLOAD_TOKENS_SAVED, 10);
        payload.put(CompactionBoundary.PAYLOAD_STRATEGY, "window");
        return SessionEvent.builder()
                .id("boundary-1")
                .sessionId("1")
                .type(EventType.COMPACTION)
                .payload(payload)
                .build();
    }

    private static long eqLong(long value) {
        return org.mockito.ArgumentMatchers.eq(value);
    }
}

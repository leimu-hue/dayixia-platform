package com.dayixia.ai.workspace.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.dayixia.ai.channel.api.ChannelAccountCatalog;
import com.dayixia.ai.channel.api.model.ChannelAccountAvailability;
import com.dayixia.ai.workspace.api.SessionSkillService;
import com.dayixia.ai.workspace.api.enums.ProjectInitStatus;
import com.dayixia.ai.workspace.api.enums.SessionStatus;
import com.dayixia.ai.workspace.api.model.SessionDeleteResult;
import com.dayixia.ai.workspace.api.model.SessionVO;
import com.dayixia.ai.workspace.config.ProjectProperties;
import com.dayixia.ai.workspace.config.ProjectQuotaProperties;
import com.dayixia.ai.workspace.converter.WorkspaceConverter;
import com.dayixia.ai.workspace.entity.AiProject;
import com.dayixia.ai.workspace.entity.AiSession;
import com.dayixia.ai.workspace.entity.AiWorkspace;
import com.dayixia.ai.workspace.mapper.AiMessageMapper;
import com.dayixia.ai.workspace.mapper.AiProjectMapper;
import com.dayixia.ai.workspace.mapper.AiSessionMapper;
import com.dayixia.ai.workspace.mapper.AiWorkspaceMapper;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.common.tx.TransactionHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Duration;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 泛化生成标志的凭证抢占、条件释放与参数边界测试。
 */
@ExtendWith(MockitoExtension.class)
class SessionServiceImplTest {

    private static final String TOKEN = "11111111-1111-1111-1111-111111111111";
    private static final String OTHER_TOKEN = "22222222-2222-2222-2222-222222222222";

    @Mock
    private AiProjectMapper projectMapper;
    @Mock
    private AiWorkspaceMapper workspaceMapper;
    @Mock
    private AiSessionMapper sessionMapper;
    @Mock
    private AiMessageMapper messageMapper;
    @Mock
    private ChannelAccountCatalog channelAccountCatalog;
    @Mock
    private ProjectProperties properties;
    @Mock
    private WorkspaceConverter converter;
    @Mock
    private TransactionHelper transactionHelper;
    @Mock
    private ObjectProvider<SessionSkillService> sessionSkillServiceProvider;
    @Mock
    private com.dayixia.ai.workspace.support.WorkspaceMessageWriter messageWriter;
    @Mock
    private com.dayixia.ai.runtime.config.ChatProperties chatProperties;
    @Mock
    private com.dayixia.common.i18n.MessageHelper messageHelper;
    @Mock
    private AiMessageSessionRepository sessionRepository;

    private SessionServiceImpl service;

    @BeforeEach
    void setUp() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "test"), AiSession.class);
        service = new SessionServiceImpl(projectMapper, workspaceMapper, sessionMapper, messageMapper,
                channelAccountCatalog, properties, converter, transactionHelper, sessionSkillServiceProvider,
                messageWriter, chatProperties, messageHelper, sessionRepository);
    }

    @Test
    void tryAcquireGeneratingTruncatesTimestampAndWritesToken() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 21, 10, 0, 0, 987_654_321);
        LocalDateTime expected = LocalDateTime.of(2026, 12, 21, 10, 0, 0);
        AiSession patch = new AiSession();
        when(converter.toSessionGeneratingPatch(true, TOKEN, expected)).thenReturn(patch);
        when(sessionMapper.update(eq(patch), any())).thenReturn(1);

        boolean acquired = service.tryAcquireGenerating(7L, TOKEN, now, Duration.ofMinutes(10));

        assertThat(acquired).isTrue();
        verify(converter).toSessionGeneratingPatch(true, TOKEN, expected);
    }

    @Test
    void tryAcquireGeneratingReclaimsExpiredFlagWithNewToken() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 21, 10, 20, 0);
        LocalDateTime staleSince = LocalDateTime.of(2026, 12, 21, 9, 0, 0);
        AiSession current = new AiSession();
        current.setId(7L);
        current.setGenerating(true);
        current.setGeneratingSince(staleSince);
        current.setStatus(com.dayixia.ai.workspace.api.enums.SessionStatus.ACTIVE);
        AiSession reclaimPatch = new AiSession();
        when(converter.toSessionGeneratingPatch(true, TOKEN, now)).thenReturn(new AiSession());
        when(sessionMapper.update(any(AiSession.class), any())).thenReturn(0);
        when(sessionMapper.selectById(7L)).thenReturn(current);
        when(converter.toSessionGeneratingPatch(null, TOKEN, now)).thenReturn(reclaimPatch);
        when(sessionMapper.update(eq(reclaimPatch), any())).thenReturn(1);

        boolean acquired = service.tryAcquireGenerating(7L, TOKEN, now, Duration.ofMinutes(10));

        assertThat(acquired).isTrue();
        verify(converter).toSessionGeneratingPatch(null, TOKEN, now);
    }

    @Test
    @SuppressWarnings("unchecked")
    void releaseGeneratingMatchesTokenInsteadOfTimestamp() {
        AiSession patch = new AiSession();
        when(converter.toSessionGeneratingPatch(false, "", null)).thenReturn(patch);
        when(sessionMapper.update(eq(patch), any())).thenReturn(1);

        service.releaseGenerating(7L, TOKEN);

        ArgumentCaptor<LambdaUpdateWrapper<AiSession>> captor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(sessionMapper).update(eq(patch), captor.capture());
        captor.getValue().getSqlSegment();
        assertThat(captor.getValue().getParamNameValuePairs().values()).contains(TOKEN);
        assertThat(captor.getValue().getParamNameValuePairs().values()).doesNotContain(OTHER_TOKEN);
    }

    @Test
    void releaseGeneratingWithWrongTokenDoesNotThrow() {
        AiSession patch = new AiSession();
        when(converter.toSessionGeneratingPatch(false, "", null)).thenReturn(patch);
        when(sessionMapper.update(eq(patch), any())).thenReturn(0);

        service.releaseGenerating(7L, OTHER_TOKEN);

        verify(sessionMapper).update(eq(patch), any());
    }

    @Test
    void tryAcquireGeneratingRejectsBlankOrOverlongToken() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 21, 10, 0, 0);
        assertThatThrownBy(() -> service.tryAcquireGenerating(7L, "", now, Duration.ofMinutes(10)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> service.tryAcquireGenerating(7L, "x".repeat(37), now, Duration.ofMinutes(10)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        verify(sessionMapper, never()).update(any(AiSession.class), any());
    }

    @Test
    void releaseGeneratingSkipsBlankToken() {
        service.releaseGenerating(7L, " ");

        verify(sessionMapper, never()).update(any(AiSession.class), any());
    }

    @Test
    void createSessionInheritsProjectEntryChannel() {
        AiProject project = project(2L);
        stubOwnedProject(project);
        when(properties.quota()).thenReturn(new ProjectQuotaProperties(20, 50, 1024L));
        when(channelAccountCatalog.checkAvailable(2L)).thenReturn(available(2L, true));
        AiSession active = session(11L, SessionStatus.ACTIVE);
        when(sessionMapper.selectOne(any())).thenReturn(active);
        when(messageMapper.selectCount(any())).thenReturn(1L);
        when(sessionMapper.selectCount(any())).thenReturn(1L);
        when(transactionHelper.executeInTransaction(any())).thenAnswer(invocation ->
                ((java.util.function.Supplier<?>) invocation.getArgument(0)).get());
        AiSession created = session(21L, SessionStatus.ACTIVE);
        created.setChannelAccountId(2L);
        when(converter.newSession(eq(10L), eq("新会话"), eq(2L), any(LocalDateTime.class))).thenReturn(created);
        SessionVO vo = new SessionVO(21L, "新会话", "ACTIVE", null, "", "");
        when(converter.toSessionVO(created)).thenReturn(vo);

        SessionVO result = service.createOrReuseActive(7L, 10L);

        assertThat(result).isEqualTo(vo);
        verify(converter).newSession(eq(10L), eq("新会话"), eq(2L), any(LocalDateTime.class));
        verify(sessionMapper).insert(created);
    }

    @Test
    void createOrReuseActiveRejectsDisabledProjectChannelBeforeReusingEmptySession() {
        stubOwnedProject(project(2L));
        when(channelAccountCatalog.checkAvailable(2L)).thenReturn(available(2L, false));

        assertThatThrownBy(() -> service.createOrReuseActive(7L, 10L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CHANNEL_ACCOUNT_NOT_AVAILABLE));
        verify(sessionMapper, never()).selectOne(any());
        verify(sessionMapper, never()).insert(any(AiSession.class));
    }

    @Test
    void createOrReuseActiveRejectsMissingProjectChannelWithoutFallback() {
        stubOwnedProject(project(0L));
        when(channelAccountCatalog.checkAvailable(0L)).thenReturn(null);

        assertThatThrownBy(() -> service.createOrReuseActive(7L, 10L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CHANNEL_ACCOUNT_NOT_FOUND));
        verify(sessionMapper, never()).insert(any(AiSession.class));
    }

    @Test
    void deleteActiveSessionRebuildInheritsProjectChannel() {
        stubOwnedProject(project(2L));
        when(properties.quota()).thenReturn(new ProjectQuotaProperties(20, 50, 1024L));
        when(transactionHelper.executeInTransaction(any())).thenAnswer(invocation ->
                ((java.util.function.Supplier<?>) invocation.getArgument(0)).get());
        AiSession target = session(11L, SessionStatus.ACTIVE);
        when(sessionMapper.selectOne(any())).thenReturn(target);
        when(channelAccountCatalog.checkAvailable(2L)).thenReturn(available(2L, true));
        SessionSkillService skillService = mock(SessionSkillService.class);
        when(sessionSkillServiceProvider.getObject()).thenReturn(skillService);
        when(sessionMapper.selectCount(any())).thenReturn(0L);
        AiSession created = session(21L, SessionStatus.ACTIVE);
        created.setChannelAccountId(2L);
        when(converter.newSession(eq(10L), eq("新会话"), eq(2L), any(LocalDateTime.class))).thenReturn(created);

        SessionDeleteResult result = service.deleteAndEnsureActive(7L, 10L, 11L);

        assertThat(result.activeSessionId()).isEqualTo(21L);
        verify(sessionMapper).deleteById(11L);
        verify(converter).newSession(eq(10L), eq("新会话"), eq(2L), any(LocalDateTime.class));
    }

    @Test
    void deleteActiveSessionIsRejectedWhenProjectChannelDisabled() {
        stubOwnedProject(project(2L));
        when(transactionHelper.executeInTransaction(any())).thenAnswer(invocation ->
                ((java.util.function.Supplier<?>) invocation.getArgument(0)).get());
        AiSession target = session(11L, SessionStatus.ACTIVE);
        when(sessionMapper.selectOne(any())).thenReturn(target);
        when(channelAccountCatalog.checkAvailable(2L)).thenReturn(available(2L, false));

        assertThatThrownBy(() -> service.deleteAndEnsureActive(7L, 10L, 11L))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CHANNEL_ACCOUNT_NOT_AVAILABLE));
        verify(sessionMapper, never()).deleteById(anyLong());
    }

    @Test
    void deleteHistorySessionDoesNotRequireAvailableChannel() {
        stubOwnedProject(project(2L));
        when(transactionHelper.executeInTransaction(any())).thenAnswer(invocation ->
                ((java.util.function.Supplier<?>) invocation.getArgument(0)).get());
        AiSession history = session(12L, SessionStatus.HISTORY);
        AiSession active = session(11L, SessionStatus.ACTIVE);
        when(sessionMapper.selectOne(any())).thenReturn(history, active);
        SessionSkillService skillService = mock(SessionSkillService.class);
        when(sessionSkillServiceProvider.getObject()).thenReturn(skillService);

        SessionDeleteResult result = service.deleteAndEnsureActive(7L, 10L, 12L);

        assertThat(result.activeSessionId()).isEqualTo(11L);
        verify(channelAccountCatalog, never()).checkAvailable(anyLong());
        verify(sessionMapper, never()).insert(any(AiSession.class));
    }

    private AiProject project(Long channelAccountId) {
        AiProject project = new AiProject();
        project.setId(10L);
        project.setWorkspaceId(5L);
        project.setChannelAccountId(channelAccountId);
        project.setInitStatus(ProjectInitStatus.READY);
        return project;
    }

    private void stubOwnedProject(AiProject project) {
        when(projectMapper.selectById(10L)).thenReturn(project);
        AiWorkspace workspace = new AiWorkspace();
        workspace.setId(5L);
        workspace.setOwnerUserId(7L);
        when(workspaceMapper.selectById(5L)).thenReturn(workspace);
    }

    private ChannelAccountAvailability available(Long id, boolean available) {
        return new ChannelAccountAvailability(id, "QQ", "bot-1", "展示名", 1, available);
    }

    private AiSession session(Long id, SessionStatus status) {
        AiSession session = new AiSession();
        session.setId(id);
        session.setProjectId(10L);
        session.setStatus(status);
        return session;
    }
}

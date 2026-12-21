package com.dayixia.ai.workspace.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.dayixia.ai.channel.api.ChannelAccountCatalog;
import com.dayixia.ai.workspace.api.SessionSkillService;
import com.dayixia.ai.workspace.config.ProjectProperties;
import com.dayixia.ai.workspace.converter.WorkspaceConverter;
import com.dayixia.ai.workspace.entity.AiSession;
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
import static org.mockito.ArgumentMatchers.eq;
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

    private SessionServiceImpl service;

    @BeforeEach
    void setUp() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "test"), AiSession.class);
        service = new SessionServiceImpl(projectMapper, workspaceMapper, sessionMapper, messageMapper,
                channelAccountCatalog, properties, converter, transactionHelper, sessionSkillServiceProvider);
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
}

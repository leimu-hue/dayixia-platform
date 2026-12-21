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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证生成标志的时间条件与数据库秒级精度一致，避免抢占写入与条件释放不相等。
 */
@ExtendWith(MockitoExtension.class)
class SessionServiceImplTest {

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
    void tryAcquireGeneratingTruncatesTimestampToSeconds() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 21, 10, 0, 0, 987_654_321);
        LocalDateTime expected = LocalDateTime.of(2026, 12, 21, 10, 0, 0);
        AiSession patch = new AiSession();
        when(converter.toSessionGeneratingPatch(true, expected)).thenReturn(patch);
        when(sessionMapper.update(eq(patch), any())).thenReturn(1);

        boolean acquired = service.tryAcquireGenerating(7L, now, Duration.ofMinutes(10));

        assertThat(acquired).isTrue();
        verify(converter).toSessionGeneratingPatch(true, expected);
    }

    @Test
    @SuppressWarnings("unchecked")
    void releaseGeneratingComparesTruncatedTimestamp() {
        LocalDateTime acquiredAt = LocalDateTime.of(2026, 12, 21, 10, 0, 0, 987_654_321);
        LocalDateTime expected = LocalDateTime.of(2026, 12, 21, 10, 0, 0);
        AiSession patch = new AiSession();
        when(converter.toSessionGeneratingPatch(false, null)).thenReturn(patch);
        when(sessionMapper.update(eq(patch), any())).thenReturn(1);

        service.releaseGenerating(7L, acquiredAt);

        ArgumentCaptor<LambdaUpdateWrapper<AiSession>> captor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(sessionMapper).update(eq(patch), captor.capture());
        captor.getValue().getSqlSegment();
        assertThat(captor.getValue().getParamNameValuePairs().values()).contains(expected);
    }
}

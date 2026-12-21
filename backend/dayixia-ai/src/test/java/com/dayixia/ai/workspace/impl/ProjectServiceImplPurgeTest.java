package com.dayixia.ai.workspace.impl;

import com.dayixia.ai.agent.config.AgentWorkspaceProperties;
import com.dayixia.ai.channel.api.ChannelAccountCatalog;
import com.dayixia.ai.workspace.api.SessionSkillService;
import com.dayixia.ai.workspace.api.WorkspaceService;
import com.dayixia.ai.workspace.config.ProjectProperties;
import com.dayixia.ai.workspace.converter.WorkspaceConverter;
import com.dayixia.ai.workspace.entity.AiProject;
import com.dayixia.ai.workspace.entity.AiWorkspace;
import com.dayixia.ai.workspace.mapper.AiMessageMapper;
import com.dayixia.ai.workspace.mapper.AiProjectMapper;
import com.dayixia.ai.workspace.mapper.AiSessionMapper;
import com.dayixia.ai.workspace.mapper.AiWorkspaceMapper;
import com.dayixia.ai.workspace.service.ProjectImportService;
import com.dayixia.common.claim.ClaimGrant;
import com.dayixia.common.claim.ClaimTokenGranter;
import com.dayixia.common.enums.ClaimDomain;
import com.dayixia.common.i18n.MessageHelper;
import com.dayixia.common.tx.TransactionHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 项目目录清理领取写入与恢复扫描测试。
 */
@ExtendWith(MockitoExtension.class)
class ProjectServiceImplPurgeTest {

    private static final String TOKEN = "66666666-6666-6666-6666-666666666666";
    private static final LocalDateTime GRANTED_AT = LocalDateTime.of(2026, 12, 21, 10, 0, 0);

    @TempDir
    Path sandboxRoot;

    @Mock
    private AiProjectMapper projectMapper;
    @Mock
    private AiWorkspaceMapper workspaceMapper;
    @Mock
    private AiSessionMapper sessionMapper;
    @Mock
    private AiMessageMapper messageMapper;
    @Mock
    private WorkspaceService workspaceService;
    @Mock
    private ChannelAccountCatalog channelAccountCatalog;
    @Mock
    private ProjectProperties properties;
    @Mock
    private ProjectImportService projectImportService;
    @Mock
    private SessionSkillService sessionSkillService;
    @Mock
    private WorkspaceConverter converter;
    @Mock
    private TransactionHelper transactionHelper;
    @Mock
    private MessageHelper messageHelper;
    @Mock
    private ClaimTokenGranter claimTokenGranter;

    private ProjectServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ProjectServiceImpl(projectMapper, workspaceMapper, sessionMapper, messageMapper,
                workspaceService, channelAccountCatalog, properties,
                new AgentWorkspaceProperties(sandboxRoot.toString()), projectImportService, sessionSkillService,
                converter, transactionHelper, messageHelper, claimTokenGranter);
    }

    private ClaimGrant grant() {
        return new ClaimGrant(TOKEN, GRANTED_AT, GRANTED_AT.plusMinutes(10));
    }

    private AiProject dueProject(Long id, int attempts) {
        AiProject project = new AiProject();
        project.setId(id);
        project.setWorkspaceId(9L);
        project.setDataPurgeAttempts(attempts);
        return project;
    }

    private AiWorkspace workspace() {
        AiWorkspace workspace = new AiWorkspace();
        workspace.setId(9L);
        workspace.setOwnerUserId(1L);
        return workspace;
    }

    @Test
    void purgeDueProjects_claimsByDomainThenDeletesAndWritesBackByToken() throws IOException {
        AiProject project = dueProject(55L, 0);
        when(projectMapper.selectDueForPurge(any(LocalDateTime.class), eq(20))).thenReturn(List.of(project));
        when(claimTokenGranter.grant(ClaimDomain.PROJECT_DATA_PURGE)).thenReturn(grant());
        when(projectMapper.claimPurge(55L, TOKEN, GRANTED_AT.plusMinutes(10), GRANTED_AT)).thenReturn(1);
        when(workspaceMapper.selectById(9L)).thenReturn(workspace());
        Path projectDir = sandboxRoot.resolve("1").resolve("55");
        Path importDir = sandboxRoot.resolve("1").resolve("55.import");
        Files.createDirectories(projectDir);
        Files.createDirectories(importDir);
        Files.writeString(projectDir.resolve("a.txt"), "a");
        when(projectMapper.markPurgeDone(eq(55L), eq(TOKEN), any(LocalDateTime.class))).thenReturn(1);

        int processed = service.purgeDueProjects(20);

        assertThat(processed).isEqualTo(1);
        assertThat(projectDir).doesNotExist();
        assertThat(importDir).doesNotExist();
        verify(claimTokenGranter).grant(ClaimDomain.PROJECT_DATA_PURGE);
        verify(projectMapper).claimPurge(55L, TOKEN, GRANTED_AT.plusMinutes(10), GRANTED_AT);
        verify(projectMapper).markPurgeDone(eq(55L), eq(TOKEN), any(LocalDateTime.class));
    }

    @Test
    void purgeDueProjects_claimLost_skipsDeletionAndWriteBack() throws IOException {
        AiProject project = dueProject(55L, 0);
        when(projectMapper.selectDueForPurge(any(LocalDateTime.class), eq(20))).thenReturn(List.of(project));
        when(claimTokenGranter.grant(ClaimDomain.PROJECT_DATA_PURGE)).thenReturn(grant());
        when(projectMapper.claimPurge(55L, TOKEN, GRANTED_AT.plusMinutes(10), GRANTED_AT)).thenReturn(0);
        Path projectDir = sandboxRoot.resolve("1").resolve("55");
        Files.createDirectories(projectDir);
        Files.writeString(projectDir.resolve("a.txt"), "a");

        int processed = service.purgeDueProjects(20);

        assertThat(processed).isZero();
        assertThat(projectDir.resolve("a.txt")).exists();
        verify(projectMapper, never()).markPurgeDone(any(), any(), any());
        verify(projectMapper, never()).markPurgeFailed(any(), any(), anyInt(), any(), any(), any());
    }

    @Test
    void purgeDueProjects_failure_writesBackRetryByToken() {
        AiProject project = dueProject(55L, 2);
        when(projectMapper.selectDueForPurge(any(LocalDateTime.class), eq(20))).thenReturn(List.of(project));
        when(claimTokenGranter.grant(ClaimDomain.PROJECT_DATA_PURGE)).thenReturn(grant());
        when(projectMapper.claimPurge(55L, TOKEN, GRANTED_AT.plusMinutes(10), GRANTED_AT)).thenReturn(1);
        when(workspaceMapper.selectById(9L)).thenReturn(null);
        when(projectMapper.markPurgeFailed(eq(55L), eq(TOKEN), eq(3), any(LocalDateTime.class), any(),
                any(LocalDateTime.class))).thenReturn(1);

        int processed = service.purgeDueProjects(20);

        assertThat(processed).isEqualTo(1);
        verify(projectMapper).markPurgeFailed(eq(55L), eq(TOKEN), eq(3), any(LocalDateTime.class), any(),
                any(LocalDateTime.class));
    }

    @Test
    void purgeDueProjects_invalidBatchSize_returnsZeroWithoutQuery() {
        assertThat(service.purgeDueProjects(0)).isZero();

        verify(projectMapper, never()).selectDueForPurge(any(), anyInt());
        verify(claimTokenGranter, never()).grant(any());
    }

    @Test
    void recoverInterruptedImports_scansRecoverableAndDelegatesToImportService() {
        AiProject first = dueProject(11L, 0);
        AiProject second = dueProject(12L, 0);
        when(projectMapper.selectRecoverableImports(any(LocalDateTime.class))).thenReturn(List.of(first, second));

        service.recoverInterruptedImports();

        verify(projectImportService).recover(11L);
        verify(projectImportService).recover(12L);
        verify(projectMapper).selectRecoverableImports(any(LocalDateTime.class));
    }
}

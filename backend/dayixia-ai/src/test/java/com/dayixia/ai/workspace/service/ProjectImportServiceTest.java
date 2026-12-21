package com.dayixia.ai.workspace.service;

import com.dayixia.ai.agent.config.AgentWorkspaceProperties;
import com.dayixia.ai.support.archive.service.ZipballDownloader;
import com.dayixia.ai.workspace.api.enums.ProjectInitSource;
import com.dayixia.ai.workspace.api.enums.ProjectInitStatus;
import com.dayixia.ai.workspace.config.ProjectProperties;
import com.dayixia.ai.workspace.entity.AiProject;
import com.dayixia.ai.workspace.entity.AiWorkspace;
import com.dayixia.ai.workspace.mapper.AiProjectMapper;
import com.dayixia.ai.workspace.mapper.AiWorkspaceMapper;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.claim.ClaimGrant;
import com.dayixia.common.claim.ClaimTokenGranter;
import com.dayixia.common.enums.ClaimDomain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 项目导入按领域统一授予、原子领取与持有者写回测试。
 */
@ExtendWith(MockitoExtension.class)
class ProjectImportServiceTest {

    private static final String TOKEN = "44444444-4444-4444-4444-444444444444";
    private static final String OTHER_TOKEN = "55555555-5555-5555-5555-555555555555";
    private static final LocalDateTime GRANTED_AT = LocalDateTime.of(2026, 12, 21, 10, 0, 0);

    @TempDir
    Path sandboxRoot;

    @Mock
    private AiProjectMapper projectMapper;
    @Mock
    private AiWorkspaceMapper workspaceMapper;
    @Mock
    private ZipballDownloader zipballDownloader;
    @Mock
    private TaskExecutor projectImportExecutor;
    @Mock
    private ClaimTokenGranter claimTokenGranter;

    private ProjectImportService service;

    @BeforeEach
    void setUp() {
        service = new ProjectImportService(projectMapper, workspaceMapper,
                new ProjectProperties(null, null, null),
                new AgentWorkspaceProperties(sandboxRoot.toString()),
                zipballDownloader, projectImportExecutor, claimTokenGranter);
    }

    private ClaimGrant grant() {
        return new ClaimGrant(TOKEN, GRANTED_AT, GRANTED_AT.plusMinutes(6));
    }

    private AiProject project(Long id, ProjectInitSource source, ProjectInitStatus status, String token) {
        AiProject project = new AiProject();
        project.setId(id);
        project.setWorkspaceId(9L);
        project.setInitSource(source);
        project.setInitStatus(status);
        project.setInitSourceUrl("");
        project.setInitClaimToken(token);
        project.setInitAttempts(0);
        project.setDeleted(0);
        return project;
    }

    private AiWorkspace workspace() {
        AiWorkspace workspace = new AiWorkspace();
        workspace.setId(9L);
        workspace.setOwnerUserId(1L);
        return workspace;
    }

    private void writeZip(Path zipPath) throws IOException {
        Files.createDirectories(zipPath.getParent());
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(zipPath))) {
            zip.putNextEntry(new ZipEntry("README.md"));
            zip.write("# hello\n".getBytes());
            zip.closeEntry();
        }
    }

    @Test
    void submit_claimsImportByGrantThenSubmitsTask() {
        when(claimTokenGranter.grant(ClaimDomain.PROJECT_IMPORT)).thenReturn(grant());
        when(projectMapper.claimImport(10L, TOKEN, GRANTED_AT.plusMinutes(6), GRANTED_AT)).thenReturn(1);

        service.submit(10L);

        verify(claimTokenGranter).grant(ClaimDomain.PROJECT_IMPORT);
        verify(projectMapper).claimImport(10L, TOKEN, GRANTED_AT.plusMinutes(6), GRANTED_AT);
        verify(projectImportExecutor).execute(any(Runnable.class));
    }

    @Test
    void submit_claimLost_doesNotSubmitOrWriteBack() {
        when(claimTokenGranter.grant(ClaimDomain.PROJECT_IMPORT)).thenReturn(grant());
        when(projectMapper.claimImport(10L, TOKEN, GRANTED_AT.plusMinutes(6), GRANTED_AT)).thenReturn(0);

        service.submit(10L);

        verify(projectImportExecutor, never()).execute(any());
        verify(projectMapper, never()).markImportFailed(any(), any(), any(Integer.class), any(), any());
    }

    @Test
    void submit_executorRejected_marksFailedWithClaimToken() {
        when(claimTokenGranter.grant(ClaimDomain.PROJECT_IMPORT)).thenReturn(grant());
        when(projectMapper.claimImport(10L, TOKEN, GRANTED_AT.plusMinutes(6), GRANTED_AT)).thenReturn(1);
        doThrow(new TaskRejectedException("rejected"))
                .when(projectImportExecutor).execute(any(Runnable.class));
        when(projectMapper.selectRawById(10L)).thenReturn(project(10L, ProjectInitSource.ZIP,
                ProjectInitStatus.IMPORTING, TOKEN));
        when(projectMapper.markImportFailed(eq(10L), eq(TOKEN), eq(ErrorCode.PROJECT_IMPORT_FAILED.getCode()),
                any(), any(LocalDateTime.class))).thenReturn(1);

        service.submit(10L);

        verify(projectMapper).markImportFailed(eq(10L), eq(TOKEN), eq(ErrorCode.PROJECT_IMPORT_FAILED.getCode()),
                any(), any(LocalDateTime.class));
    }

    @Test
    void execute_success_writesReadyByTokenAndMovesExtractedFiles() throws IOException {
        AiProject raw = project(10L, ProjectInitSource.ZIP, ProjectInitStatus.IMPORTING, TOKEN);
        when(projectMapper.selectRawById(10L)).thenReturn(raw);
        when(workspaceMapper.selectById(9L)).thenReturn(workspace());
        Path staging = sandboxRoot.resolve("1").resolve("10.import");
        Files.createDirectories(staging);
        writeZip(staging.resolve("source.zip"));
        when(projectMapper.markImportReady(eq(10L), eq(TOKEN), any(LocalDateTime.class))).thenReturn(1);

        service.execute(10L, TOKEN);

        verify(projectMapper).markImportReady(eq(10L), eq(TOKEN), any(LocalDateTime.class));
        assertThat(sandboxRoot.resolve("1").resolve("10").resolve("README.md")).exists();
        assertThat(staging).doesNotExist();
        verify(projectMapper, never()).markImportFailed(any(), any(), any(Integer.class), any(), any());
    }

    @Test
    void execute_ownershipLost_stopsWithoutWriteBackOrStagingCleanup() {
        AiProject raw = project(10L, ProjectInitSource.ZIP, ProjectInitStatus.IMPORTING, OTHER_TOKEN);
        when(projectMapper.selectRawById(10L)).thenReturn(raw);
        when(workspaceMapper.selectById(9L)).thenReturn(workspace());

        service.execute(10L, TOKEN);

        verify(projectMapper, never()).markImportReady(any(), any(), any());
        verify(projectMapper, never()).markImportFailed(any(), any(), any(Integer.class), any(), any());
    }

    @Test
    void execute_failure_cleansStagingAndWritesFailedByToken() {
        AiProject raw = project(10L, ProjectInitSource.ZIP, ProjectInitStatus.IMPORTING, TOKEN);
        when(projectMapper.selectRawById(10L)).thenReturn(raw);
        when(workspaceMapper.selectById(9L)).thenReturn(workspace());
        when(projectMapper.markImportFailed(eq(10L), eq(TOKEN), eq(ErrorCode.PROJECT_IMPORT_FAILED.getCode()),
                any(), any(LocalDateTime.class))).thenReturn(1);

        service.execute(10L, TOKEN);

        verify(projectMapper).markImportFailed(eq(10L), eq(TOKEN), eq(ErrorCode.PROJECT_IMPORT_FAILED.getCode()),
                any(), any(LocalDateTime.class));
        assertThat(sandboxRoot.resolve("1").resolve("10.import").resolve("extract")).doesNotExist();
    }
}

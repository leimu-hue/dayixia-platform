package com.dayixia.ai.workspace.service;

import com.dayixia.ai.agent.config.AgentWorkspaceProperties;
import com.dayixia.ai.support.archive.enums.Kind;
import com.dayixia.ai.support.archive.exception.ArchiveException;
import com.dayixia.ai.support.archive.service.SafeZipExtractor;
import com.dayixia.ai.support.archive.service.ZipballDownloader;
import com.dayixia.ai.workspace.api.enums.ProjectInitSource;
import com.dayixia.ai.workspace.api.enums.ProjectInitStatus;
import com.dayixia.ai.workspace.config.ProjectProperties;
import com.dayixia.ai.workspace.entity.AiProject;
import com.dayixia.ai.workspace.entity.AiWorkspace;
import com.dayixia.ai.workspace.exception.DeletedAbortException;
import com.dayixia.ai.workspace.exception.ImportFailureException;
import com.dayixia.ai.workspace.mapper.AiProjectMapper;
import com.dayixia.ai.workspace.mapper.AiWorkspaceMapper;
import com.dayixia.ai.workspace.support.WorkspaceFileSupport;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 项目初始内容异步导入执行与提交。
 */
@Slf4j
@Service
public class ProjectImportService {

    private static final Pattern GITHUB_URL = Pattern.compile("^https://github\\.com/([^/]+)/([^/]+)$");

    private final AiProjectMapper projectMapper;
    private final AiWorkspaceMapper workspaceMapper;
    private final ProjectProperties properties;
    private final AgentWorkspaceProperties workspaceProperties;
    private final ZipballDownloader zipballDownloader;
    private final TaskExecutor projectImportExecutor;
    private final Set<Long> inFlight = ConcurrentHashMap.newKeySet();

    /**
     * 构造项目导入服务。
     *
     * @param projectMapper         项目 Mapper
     * @param workspaceMapper       工作区 Mapper
     * @param properties            项目配额与导入限制配置
     * @param workspaceProperties   沙箱根目录配置
     * @param zipballDownloader     GitHub 仓库包下载器
     * @param projectImportExecutor 项目导入线程池
     */
    public ProjectImportService(
            AiProjectMapper projectMapper,
            AiWorkspaceMapper workspaceMapper,
            ProjectProperties properties,
            AgentWorkspaceProperties workspaceProperties,
            ZipballDownloader zipballDownloader,
            @Qualifier("projectImportExecutor") TaskExecutor projectImportExecutor) {
        this.projectMapper = projectMapper;
        this.workspaceMapper = workspaceMapper;
        this.properties = properties;
        this.workspaceProperties = workspaceProperties;
        this.zipballDownloader = zipballDownloader;
        this.projectImportExecutor = projectImportExecutor;
    }

    /**
     * 提交异步导入任务。
     *
     * @param projectId 项目 ID
     */
    public void submit(Long projectId) {
        if (projectId == null) {
            return;
        }
        if (!inFlight.add(projectId)) {
            log.debug("Project import already in flight projectId={}", projectId);
            return;
        }
        try {
            projectImportExecutor.execute(() -> runTask(projectId));
        } catch (TaskRejectedException e) {
            inFlight.remove(projectId);
            log.warn("Project import submission rejected projectId={}", projectId);
            markRejected(projectId);
        }
    }

    /**
     * 恢复中断的导入任务；本实例在途任务跳过，否则重新提交。
     *
     * @param projectId 项目 ID
     */
    public void recover(Long projectId) {
        if (projectId == null || inFlight.contains(projectId)) {
            return;
        }
        submit(projectId);
    }

    private void runTask(Long projectId) {
        try {
            execute(projectId);
        } catch (RuntimeException e) {
            log.error("Unexpected project import task failure projectId={}", projectId, e);
            markFailedIfActive(projectId, ErrorCode.PROJECT_IMPORT_FAILED,
                    WorkspaceFileSupport.sanitizeSummary(e.getClass().getSimpleName() + ": " + e.getMessage()));
        } finally {
            inFlight.remove(projectId);
        }
    }

    /**
     * 执行一次导入；任务入口捕获所有异常并转换为失败状态，不向线程池抛出。
     *
     * @param projectId 项目 ID
     */
    public void execute(Long projectId) {
        if (projectId == null) {
            return;
        }
        AiProject raw = projectMapper.selectRawById(projectId);
        if (raw == null) {
            return;
        }
        Path importDir = null;
        try {
            Long ownerUserId = resolveOwner(raw);
            if (ownerUserId != null && ownerUserId > 0) {
                importDir = rootPath().resolve(String.valueOf(ownerUserId))
                        .resolve(projectId + ".import");
            }
            if (isDeleted(raw)) {
                deleteQuietly(importDir);
                return;
            }
            if (raw.getInitStatus() != ProjectInitStatus.IMPORTING
                    || raw.getInitSource() == null || raw.getInitSource() == ProjectInitSource.BLANK) {
                return;
            }
            if (ownerUserId == null || ownerUserId <= 0 || importDir == null) {
                throw new ImportFailureException(ErrorCode.PROJECT_IMPORT_FAILED, "project workspace owner is missing");
            }
            boolean github = raw.getInitSource() == ProjectInitSource.GITHUB;
            Path zipPath = importDir.resolve("source.zip");
            Path extractDir = importDir.resolve("extract");
            Path finalDir = rootPath().resolve(String.valueOf(ownerUserId)).resolve(String.valueOf(projectId));
            long deadline = System.nanoTime() + properties.importConfig().totalTimeout().toNanos();
            try {
                checkAborted(projectId, deadline);
                Files.createDirectories(importDir);
                if (github) {
                    String sourceUrl = raw.getInitSourceUrl() == null ? "" : raw.getInitSourceUrl().trim();
                    Matcher matcher = GITHUB_URL.matcher(sourceUrl);
                    if (!matcher.matches()) {
                        throw new ImportFailureException(ErrorCode.PROJECT_IMPORT_FAILED, "GitHub source url is missing or invalid");
                    }
                    WorkspaceFileSupport.deleteIfExistsNoFollow(zipPath);
                    checkAborted(projectId, deadline);
                    try (OutputStream output = Files.newOutputStream(zipPath, StandardOpenOption.CREATE_NEW,
                            StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS)) {
                        zipballDownloader.downloadGitHub(matcher.group(1), matcher.group(2), null, output,
                                properties.importConfig().archiveLimits());
                    }
                } else {
                    if (!Files.exists(zipPath, LinkOption.NOFOLLOW_LINKS)
                            || Files.isSymbolicLink(zipPath)
                            || !Files.isRegularFile(zipPath, LinkOption.NOFOLLOW_LINKS)) {
                        throw new ImportFailureException(ErrorCode.PROJECT_IMPORT_FAILED, "source zip is missing");
                    }
                }
                checkAborted(projectId, deadline);
                WorkspaceFileSupport.deleteRecursivelyNoFollow(extractDir);
                new SafeZipExtractor().extract(zipPath, extractDir, properties.importConfig().archiveLimits());
                checkAborted(projectId, deadline);
                WorkspaceFileSupport.deleteRecursivelyNoFollow(finalDir);
                Path parent = finalDir.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                if (Files.exists(extractDir, LinkOption.NOFOLLOW_LINKS)) {
                    Files.move(extractDir, finalDir);
                } else {
                    Files.createDirectories(finalDir);
                }
                checkAborted(projectId, deadline);
                WorkspaceFileSupport.deleteRecursivelyNoFollow(importDir);
                projectMapper.markImportReady(projectId, LocalDateTime.now());
                log.info("Project import succeeded projectId={} source={}", projectId, raw.getInitSource());
            } catch (DeletedAbortException e) {
                deleteQuietly(importDir);
            } catch (ArchiveException e) {
                cleanupFailedImport(importDir, extractDir, github ? zipPath : null);
                ErrorCode errorCode = mapArchiveError(e.kind());
                markFailedIfActive(projectId, errorCode, WorkspaceFileSupport.sanitizeSummary(e.getMessage()));
                log.warn("Project import failed projectId={} errorCode={} kind={}",
                        projectId, errorCode.name(), e.kind());
            } catch (ImportFailureException e) {
                cleanupFailedImport(importDir, extractDir, github ? zipPath : null);
                markFailedIfActive(projectId, e.errorCode(), WorkspaceFileSupport.sanitizeSummary(e.detail()));
                log.warn("Project import failed projectId={} errorCode={}", projectId, e.errorCode().name());
            } catch (BusinessException e) {
                cleanupFailedImport(importDir, extractDir, github ? zipPath : null);
                ErrorCode errorCode = e.getErrorCode() == ErrorCode.PROJECT_IMPORT_TIMEOUT
                        ? ErrorCode.PROJECT_IMPORT_TIMEOUT : ErrorCode.PROJECT_IMPORT_FAILED;
                markFailedIfActive(projectId, errorCode, WorkspaceFileSupport.sanitizeSummary(e.getMessage()));
                log.warn("Project import failed projectId={} errorCode={}", projectId, errorCode.name(), e);
            } catch (IOException | RuntimeException e) {
                cleanupFailedImport(importDir, extractDir, github ? zipPath : null);
                String detail = e.getClass().getSimpleName() + ": " + e.getMessage();
                markFailedIfActive(projectId, ErrorCode.PROJECT_IMPORT_FAILED,
                        WorkspaceFileSupport.sanitizeSummary(detail));
                log.error("Project import failed projectId={} errorCode=PROJECT_IMPORT_FAILED",
                        projectId, e);
            }
        } catch (RuntimeException e) {
            log.error("Unexpected project import failure projectId={}", projectId, e);
            markFailedIfActive(projectId, ErrorCode.PROJECT_IMPORT_FAILED,
                    WorkspaceFileSupport.sanitizeSummary(e.getClass().getSimpleName() + ": " + e.getMessage()));
        }
    }

    private void checkAborted(Long projectId, long deadline) {
        AiProject current = projectMapper.selectRawById(projectId);
        if (current == null || isDeleted(current)) {
            throw new DeletedAbortException();
        }
        if (System.nanoTime() - deadline > 0) {
            throw new ImportFailureException(ErrorCode.PROJECT_IMPORT_TIMEOUT, "project import timed out");
        }
    }

    private void cleanupFailedImport(Path importDir, Path extractDir, Path githubZip) {
        deleteQuietly(extractDir);
        if (githubZip != null) {
            deleteQuietly(githubZip);
        }
    }

    private void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            WorkspaceFileSupport.deleteRecursivelyNoFollow(path);
        } catch (IOException e) {
            log.warn("Failed to cleanup project import path={}", path, e);
        }
    }

    private void markRejected(Long projectId) {
        AiProject raw = projectMapper.selectRawById(projectId);
        if (raw == null || isDeleted(raw)) {
            return;
        }
        markFailedIfActive(projectId, ErrorCode.PROJECT_IMPORT_FAILED, "project import executor rejected task");
    }

    private void markFailedIfActive(Long projectId, ErrorCode errorCode, String summary) {
        AiProject raw = projectMapper.selectRawById(projectId);
        if (raw == null || isDeleted(raw)) {
            return;
        }
        String detail = WorkspaceFileSupport.sanitizeSummary(summary);
        int updated = projectMapper.markImportFailed(projectId, errorCode.getCode(), detail, LocalDateTime.now());
        if (updated == 0) {
            log.debug("Skip mark import failed because project state changed projectId={}", projectId);
        }
    }

    private Long resolveOwner(AiProject project) {
        if (project.getWorkspaceId() == null) {
            return null;
        }
        AiWorkspace workspace = workspaceMapper.selectById(project.getWorkspaceId());
        return workspace == null ? null : workspace.getOwnerUserId();
    }

    private Path rootPath() {
        return Path.of(workspaceProperties.root()).toAbsolutePath().normalize();
    }

    private static boolean isDeleted(AiProject project) {
        return project.getDeleted() != null && project.getDeleted() == 1;
    }

    private static ErrorCode mapArchiveError(Kind kind) {
        return switch (kind) {
            case FORBIDDEN -> ErrorCode.PROJECT_IMPORT_SOURCE_FORBIDDEN;
            case TIMEOUT -> ErrorCode.PROJECT_IMPORT_TIMEOUT;
            case INVALID, TOO_LARGE -> ErrorCode.PROJECT_IMPORT_INVALID;
            case FAILED -> ErrorCode.PROJECT_IMPORT_FAILED;
        };
    }
}

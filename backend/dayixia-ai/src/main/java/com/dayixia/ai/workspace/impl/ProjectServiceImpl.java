package com.dayixia.ai.workspace.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.dayixia.ai.agent.config.AgentWorkspaceProperties;
import com.dayixia.ai.channel.api.ChannelAccessPolicy;
import com.dayixia.ai.channel.api.model.ChannelAccessIdentity;
import com.dayixia.ai.channel.api.model.ChannelAccessibleAccount;
import com.dayixia.ai.channel.api.model.ChannelAccountAvailability;
import com.dayixia.ai.workspace.api.ProjectService;
import com.dayixia.ai.workspace.api.SessionSkillService;
import com.dayixia.ai.workspace.api.WorkspaceService;
import com.dayixia.ai.workspace.api.enums.ProjectInitSource;
import com.dayixia.ai.workspace.api.enums.ProjectInitStatus;
import com.dayixia.ai.workspace.api.enums.SessionStatus;
import com.dayixia.ai.workspace.api.model.*;
import com.dayixia.ai.workspace.config.ProjectProperties;
import com.dayixia.ai.workspace.converter.WorkspaceConverter;
import com.dayixia.ai.workspace.entity.AiProject;
import com.dayixia.ai.workspace.entity.AiSession;
import com.dayixia.ai.workspace.entity.AiWorkspace;
import com.dayixia.ai.workspace.mapper.AiMessageMapper;
import com.dayixia.ai.workspace.mapper.AiProjectMapper;
import com.dayixia.ai.workspace.mapper.AiSessionMapper;
import com.dayixia.ai.workspace.mapper.AiWorkspaceMapper;
import com.dayixia.ai.workspace.service.ProjectImportService;
import com.dayixia.ai.workspace.support.WorkspaceFileSupport;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.PageParams;
import com.dayixia.common.PageResult;
import com.dayixia.common.claim.ClaimGrant;
import com.dayixia.common.claim.ClaimTokenGranter;
import com.dayixia.common.enums.ClaimDomain;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.common.i18n.MessageHelper;
import com.dayixia.common.tx.TransactionHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PushbackInputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 项目领域实现：创建、查询、改名、逻辑删除、失败重试、管理员只读、恢复与清理。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProjectServiceImpl implements ProjectService {

    private static final String DEFAULT_PROJECT_NAME = "未命名项目";
    private static final String DEFAULT_SESSION_TITLE = "新会话";
    private static final int MAX_NAME_LENGTH = 64;
    private static final int MAX_DESCRIPTION_LENGTH = 512;
    private static final int MAX_KEYWORD_LENGTH = 64;
    private static final Pattern GITHUB_URL = Pattern.compile(
            "^https://github\\.com/([A-Za-z0-9._-]+)/([A-Za-z0-9._-]+?)(?:\\.git)?/?$");
    private static final byte[] ZIP_MAGIC = new byte[]{'P', 'K', 3, 4};

    private final AiProjectMapper projectMapper;
    private final AiWorkspaceMapper workspaceMapper;
    private final AiSessionMapper sessionMapper;
    private final AiMessageMapper messageMapper;
    private final WorkspaceService workspaceService;
    private final ChannelAccessPolicy channelAccessPolicy;
    private final ProjectProperties properties;
    private final AgentWorkspaceProperties workspaceProperties;
    private final ProjectImportService projectImportService;
    private final SessionSkillService sessionSkillService;
    private final WorkspaceConverter converter;
    private final TransactionHelper transactionHelper;
    private final MessageHelper messageHelper;
    private final ClaimTokenGranter claimTokenGranter;

    @Override
    public ProjectDetail createBlank(Long ownerUserId, ChannelAccessIdentity identity, ProjectCreateCommand command) {
        return createProject(ownerUserId, identity, command == null ? null : command.channelAccountId(),
                command == null ? null : command.name(),
                command == null ? null : command.description(), ProjectInitSource.BLANK,
                ProjectInitStatus.READY, "", null, 0L);
    }

    @Override
    public ProjectDetail createWithZip(Long ownerUserId, ChannelAccessIdentity identity, ProjectZipCommand command,
                                       InputStream zip, long zipBytes) {
        if (zip == null || zipBytes <= 0) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "file");
        }
        if (zipBytes > properties.importConfig().maxZipBytes()) {
            throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
        }
        PushbackInputStream checked = verifyZipMagic(zip);
        return createProject(ownerUserId, identity, command == null ? null : command.channelAccountId(),
                command == null ? null : command.name(),
                command == null ? null : command.description(), ProjectInitSource.ZIP,
                ProjectInitStatus.IMPORTING, "", checked, zipBytes);
    }

    @Override
    public ProjectDetail createWithGithub(Long ownerUserId, ChannelAccessIdentity identity,
                                          ProjectGithubCommand command) {
        if (command == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "url");
        }
        String normalizedUrl = normalizeGithubUrl(command.url());
        return createProject(ownerUserId, identity, command.channelAccountId(), command.name(), command.description(),
                ProjectInitSource.GITHUB, ProjectInitStatus.IMPORTING, normalizedUrl, null, 0L);
    }

    @Override
    public List<ProjectChannelOption> listEntryChannels(ChannelAccessIdentity identity) {
        List<ChannelAccessibleAccount> accessible = channelAccessPolicy.listAccessible(identity);
        return accessible.stream()
                .map(account -> new ProjectChannelOption(
                        account.id(),
                        account.channelType(),
                        account.accountKey(),
                        account.displayName(),
                        account.isDefault()))
                .toList();
    }

    private ProjectDetail createProject(Long ownerUserId, ChannelAccessIdentity identity, Long channelAccountId,
                                        String rawName, String rawDescription,
                                        ProjectInitSource source, ProjectInitStatus initialStatus,
                                        String sourceUrl, InputStream zip, long zipBytes) {
        if (ownerUserId == null || ownerUserId <= 0) {
            throw new BusinessException(ErrorCode.NOT_LOGGED_IN);
        }
        Long workspaceId = workspaceService.getOrCreateWorkspaceId(ownerUserId);
        String name = normalizeCreateName(rawName);
        String description = normalizeDescription(rawDescription, "");
        long projectCount = projectMapper.selectCount(new LambdaQueryWrapper<AiProject>()
                .eq(AiProject::getWorkspaceId, workspaceId));
        if (projectCount >= properties.quota().maxPerUser()) {
            throw new BusinessException(ErrorCode.PROJECT_QUOTA_EXCEEDED);
        }
        if (projectMapper.selectCount(new LambdaQueryWrapper<AiProject>()
                .eq(AiProject::getWorkspaceId, workspaceId)
                .eq(AiProject::getName, name)) > 0) {
            throw new BusinessException(ErrorCode.PROJECT_NAME_EXISTS);
        }
        ChannelAccountAvailability channel = channelAccessPolicy.requireAccessible(identity, channelAccountId);
        AtomicReference<Path> importDirHolder = new AtomicReference<>();
        try {
            Path importDir = rootPath().resolve(String.valueOf(ownerUserId));
            ProjectDetail detail = transactionHelper.executeInTransaction(() -> {
                LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
                AiProject project = converter.newProject(workspaceId, channel.id(), name, description, source,
                        initialStatus, sourceUrl, now);
                projectMapper.insert(project);
                if (source == ProjectInitSource.ZIP) {
                    Path staging = importDir.resolve(project.getId() + ".import");
                    importDirHolder.set(staging);
                    try {
                        Files.createDirectories(staging);
                        Path zipPath = staging.resolve("source.zip");
                        try (OutputStream output = Files.newOutputStream(zipPath, StandardOpenOption.CREATE_NEW,
                                StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS)) {
                            copyLimited(zip, output, properties.importConfig().maxZipBytes());
                        }
                    } catch (IOException e) {
                        try {
                            WorkspaceFileSupport.deleteRecursivelyNoFollow(staging);
                        } catch (IOException cleanupFailure) {
                            e.addSuppressed(cleanupFailure);
                        }
                        log.error("Failed to write project zip staging file ownerUserId={} projectId={}",
                                ownerUserId, project.getId(), e);
                        throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
                    }
                }
                AiSession session = converter.newSession(project.getId(), DEFAULT_SESSION_TITLE, channel.id(), now);
                sessionMapper.insert(session);
                return toDetail(project, 1, session.getId());
            });
            importDirHolder.set(null);
            if (source != ProjectInitSource.BLANK) {
                projectImportService.submit(detail.id());
            }
            return detail;
        } catch (DuplicateKeyException e) {
            cleanupImportDir(importDirHolder.get());
            throw new BusinessException(ErrorCode.PROJECT_NAME_EXISTS, e);
        } catch (RuntimeException e) {
            cleanupImportDir(importDirHolder.get());
            throw e;
        }
    }

    private PushbackInputStream verifyZipMagic(InputStream zip) {
        PushbackInputStream pushback = new PushbackInputStream(zip, ZIP_MAGIC.length);
        byte[] header = new byte[ZIP_MAGIC.length];
        int read;
        try {
            read = pushback.read(header);
            if (read < ZIP_MAGIC.length) {
                throw new BusinessException(ErrorCode.PROJECT_IMPORT_INVALID);
            }
            for (int i = 0; i < ZIP_MAGIC.length; i++) {
                if (header[i] != ZIP_MAGIC[i]) {
                    throw new BusinessException(ErrorCode.PROJECT_IMPORT_INVALID);
                }
            }
            pushback.unread(header, 0, header.length);
            return pushback;
        } catch (IOException e) {
            log.warn("Failed to read uploaded zip header", e);
            throw new BusinessException(ErrorCode.PROJECT_IMPORT_INVALID, e);
        }
    }

    private static void copyLimited(InputStream input, OutputStream output, long maxBytes) throws IOException {
        byte[] buffer = new byte[8192];
        long total = 0;
        int read;
        while ((read = input.read(buffer)) != -1) {
            if (read == 0) {
                continue;
            }
            total += read;
            if (total > maxBytes) {
                throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
            }
            output.write(buffer, 0, read);
        }
    }

    private static String normalizeGithubUrl(String rawUrl) {
        String value = rawUrl == null ? "" : rawUrl.trim();
        Matcher matcher = GITHUB_URL.matcher(value);
        if (!matcher.matches()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "url");
        }
        return "https://github.com/" + matcher.group(1) + "/" + matcher.group(2);
    }

    private static String normalizeCreateName(String rawName) {
        String name = rawName == null ? "" : rawName.trim();
        if (name.isEmpty()) {
            return DEFAULT_PROJECT_NAME;
        }
        if (codePoints(name) > MAX_NAME_LENGTH) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "name");
        }
        return name;
    }

    private static String normalizeUpdateName(String rawName) {
        String name = rawName == null ? "" : rawName.trim();
        if (name.isEmpty() || codePoints(name) > MAX_NAME_LENGTH) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "name");
        }
        return name;
    }

    private static String normalizeDescription(String rawDescription, String current) {
        if (rawDescription == null) {
            return current == null ? "" : current;
        }
        if (codePoints(rawDescription) > MAX_DESCRIPTION_LENGTH) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "description");
        }
        return rawDescription;
    }

    private static int codePoints(String value) {
        return value.codePointCount(0, value.length());
    }

    private static String normalizeKeyword(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        String trimmed = keyword.trim();
        if (codePoints(trimmed) > MAX_KEYWORD_LENGTH) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "keyword");
        }
        return trimmed;
    }

    @Override
    public PageResult<ProjectSummary> listOwned(Long ownerUserId, ProjectPageQuery query) {
        if (ownerUserId == null || ownerUserId <= 0) {
            throw new BusinessException(ErrorCode.NOT_LOGGED_IN);
        }
        PageParams params = PageParams.normalize(query == null ? null : query.page(),
                query == null ? null : query.size());
        String keyword = normalizeKeyword(query == null ? null : query.keyword());
        AiWorkspace workspace = workspaceMapper.selectActiveByOwner(ownerUserId);
        if (workspace == null) {
            return new PageResult<>(0L, params.page(), params.size(), List.of());
        }
        LambdaQueryWrapper<AiProject> wrapper = new LambdaQueryWrapper<AiProject>()
                .eq(AiProject::getWorkspaceId, workspace.getId());
        if (keyword != null) {
            wrapper.like(AiProject::getName, keyword);
        }
        wrapper.orderByDesc(AiProject::getUpdateTime).orderByDesc(AiProject::getId);
        IPage<AiProject> page = projectMapper.selectPage(new Page<>(params.page(), params.size()), wrapper);
        Map<Long, Long> sessionCounts = countSessionsByProjects(
                page.getRecords().stream().map(AiProject::getId).toList());
        List<ProjectSummary> list = page.getRecords().stream().map(project ->
                converter.toProjectSummary(project, sessionCounts.getOrDefault(project.getId(), 0L))).toList();
        return new PageResult<>(page.getTotal(), params.page(), params.size(), list);
    }

    @Override
    public ProjectDetail getOwned(Long ownerUserId, Long projectId) {
        AiProject project = requireOwnedProject(ownerUserId, projectId);
        return toDetail(project);
    }

    @Override
    public ProjectDetail rename(Long ownerUserId, Long projectId, ProjectUpdateCommand command) {
        AiProject project = requireOwnedProject(ownerUserId, projectId);
        if (command == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "name");
        }
        String name = normalizeUpdateName(command.name());
        String description = normalizeDescription(command.description(), project.getDescription());
        long duplicate = projectMapper.selectCount(new LambdaQueryWrapper<AiProject>()
                .eq(AiProject::getWorkspaceId, project.getWorkspaceId())
                .eq(AiProject::getName, name)
                .ne(AiProject::getId, projectId));
        if (duplicate > 0) {
            throw new BusinessException(ErrorCode.PROJECT_NAME_EXISTS);
        }
        AiProject patch = converter.toProjectRenamePatch(projectId, name, description);
        try {
            if (projectMapper.updateById(patch) == 0) {
                throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND);
            }
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.PROJECT_NAME_EXISTS, e);
        }
        return getOwned(ownerUserId, projectId);
    }

    @Override
    public void delete(Long ownerUserId, Long projectId) {
        if (ownerUserId == null || ownerUserId <= 0) {
            throw new BusinessException(ErrorCode.NOT_LOGGED_IN);
        }
        AiProject raw = projectId == null ? null : projectMapper.selectRawById(projectId);
        if (raw == null) {
            throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND);
        }
        AiWorkspace workspace = workspaceMapper.selectById(raw.getWorkspaceId());
        if (workspace == null || !ownerUserId.equals(workspace.getOwnerUserId())) {
            throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND);
        }
        if (raw.getDeleted() != null && raw.getDeleted() == 1) {
            return;
        }
        transactionHelper.executeInTransactionWithoutResult(() -> {
            LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
            AiProject patch = converter.toProjectPurgePatch(now);
            projectMapper.update(patch, new LambdaUpdateWrapper<AiProject>()
                    .eq(AiProject::getId, projectId)
                    .eq(AiProject::getDeleted, 0));
            if (projectMapper.deleteById(projectId) == 0) {
                return;
            }
            List<AiSession> sessions = sessionMapper.selectList(new LambdaQueryWrapper<AiSession>()
                    .select(AiSession::getId)
                    .eq(AiSession::getProjectId, projectId));
            List<Long> sessionIds = sessions.stream().map(AiSession::getId).toList();
            sessionMapper.delete(new LambdaQueryWrapper<AiSession>()
                    .eq(AiSession::getProjectId, projectId));
            if (!sessionIds.isEmpty()) {
                sessionSkillService.removeForSessions(sessionIds);
            }
        });
    }

    @Override
    public ProjectDetail retryImport(Long ownerUserId, Long projectId) {
        AiProject project = requireOwnedProject(ownerUserId, projectId);
        if (project.getInitStatus() != ProjectInitStatus.FAILED
                || project.getInitSource() == null || project.getInitSource() == ProjectInitSource.BLANK) {
            throw new BusinessException(ErrorCode.PROJECT_IMPORT_STATE_INVALID);
        }
        Path finalDir = rootPath().resolve(String.valueOf(ownerUserId)).resolve(String.valueOf(projectId));
        Path importDir = rootPath().resolve(String.valueOf(ownerUserId)).resolve(projectId + ".import");
        Path extractDir = importDir.resolve("extract");
        try {
            WorkspaceFileSupport.deleteRecursivelyNoFollow(finalDir);
            WorkspaceFileSupport.deleteRecursivelyNoFollow(extractDir);
        } catch (IOException e) {
            log.error("Failed to cleanup project directory before retry ownerUserId={} projectId={}",
                    ownerUserId, projectId, e);
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
        int nextAttempts = (project.getInitAttempts() == null ? 0 : project.getInitAttempts()) + 1;
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        transactionHelper.executeInTransactionWithoutResult(() -> {
            AiProject patch = converter.toProjectRetryPatch(projectId, nextAttempts, now);
            if (projectMapper.updateById(patch) == 0) {
                throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND);
            }
        });
        projectImportService.submit(projectId);
        converter.applyProjectRetry(project, nextAttempts, now);
        return toDetail(project);
    }

    @Override
    public PageResult<AdminProjectRow> listAll(ProjectPageQuery query, Long ownerUserIdFilter) {
        PageParams params = PageParams.normalize(query == null ? null : query.page(),
                query == null ? null : query.size());
        String keyword = normalizeKeyword(query == null ? null : query.keyword());
        List<Long> workspaceIds = null;
        if (ownerUserIdFilter != null) {
            workspaceIds = workspaceMapper.selectList(new LambdaQueryWrapper<AiWorkspace>()
                    .select(AiWorkspace::getId)
                    .eq(AiWorkspace::getOwnerUserId, ownerUserIdFilter))
                    .stream().map(AiWorkspace::getId).toList();
            if (workspaceIds.isEmpty()) {
                return new PageResult<>(0L, params.page(), params.size(), List.of());
            }
        }
        LambdaQueryWrapper<AiProject> wrapper = new LambdaQueryWrapper<>();
        if (workspaceIds != null) {
            wrapper.in(AiProject::getWorkspaceId, workspaceIds);
        }
        if (keyword != null) {
            wrapper.like(AiProject::getName, keyword);
        }
        wrapper.orderByDesc(AiProject::getUpdateTime).orderByDesc(AiProject::getId);
        IPage<AiProject> page = projectMapper.selectPage(new Page<>(params.page(), params.size()), wrapper);
        List<Long> projectIds = page.getRecords().stream().map(AiProject::getId).toList();
        Map<Long, Long> sessionCounts = countSessionsByProjects(projectIds);
        Set<Long> workspaceIdSet = page.getRecords().stream().map(AiProject::getWorkspaceId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, Long> owners = new HashMap<>();
        if (!workspaceIdSet.isEmpty()) {
            for (AiWorkspace workspace : workspaceMapper.selectList(new LambdaQueryWrapper<AiWorkspace>()
                    .select(AiWorkspace::getId, AiWorkspace::getOwnerUserId)
                    .in(AiWorkspace::getId, workspaceIdSet))) {
                owners.put(workspace.getId(), workspace.getOwnerUserId());
            }
        }
        List<AdminProjectRow> list = page.getRecords().stream().map(project ->
                converter.toAdminProjectRow(project, owners.getOrDefault(project.getWorkspaceId(), 0L),
                        sessionCounts.getOrDefault(project.getId(), 0L))).toList();
        return new PageResult<>(page.getTotal(), params.page(), params.size(), list);
    }

    @Override
    public AdminProjectDetail getAny(Long projectId) {
        AiProject project = projectId == null ? null : projectMapper.selectById(projectId);
        if (project == null) {
            throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND);
        }
        AiWorkspace workspace = workspaceMapper.selectById(project.getWorkspaceId());
        Long ownerUserId = workspace == null ? 0L : workspace.getOwnerUserId();
        int limit = properties.quota().maxSessionsPerProject();
        List<AiSession> sessions = sessionMapper.selectList(new LambdaQueryWrapper<AiSession>()
                .eq(AiSession::getProjectId, projectId)
                .last("ORDER BY CASE WHEN status = 'ACTIVE' THEN 0 ELSE 1 END, update_time DESC, id DESC LIMIT "
                        + limit));
        List<SessionVO> sessionVOs = sessions.stream().map(converter::toSessionVO).toList();
        return converter.toAdminProjectDetail(project, ownerUserId, sessionVOs);
    }

    @Override
    public void recoverInterruptedImports() {
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        List<AiProject> interrupted = projectMapper.selectRecoverableImports(now);
        for (AiProject project : interrupted) {
            projectImportService.recover(project.getId());
        }
        log.info("Recovered interrupted project imports count={}", interrupted.size());
    }

    @Override
    public int purgeDueProjects(int batchSize) {
        if (batchSize <= 0) {
            return 0;
        }
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        List<AiProject> due = projectMapper.selectDueForPurge(now, batchSize);
        int processed = 0;
        for (AiProject project : due) {
            ClaimGrant grant = claimTokenGranter.grant(ClaimDomain.PROJECT_DATA_PURGE);
            int claimed = projectMapper.claimPurge(project.getId(), grant.token(), grant.leaseExpiresAt(),
                    grant.grantedAt());
            if (claimed == 0) {
                continue;
            }
            try {
                AiWorkspace workspace = workspaceMapper.selectById(project.getWorkspaceId());
                Long ownerUserId = workspace == null ? null : workspace.getOwnerUserId();
                if (ownerUserId == null || ownerUserId <= 0) {
                    throw new IOException("project workspace owner is missing");
                }
                Path userDir = rootPath().resolve(String.valueOf(ownerUserId));
                WorkspaceFileSupport.deleteRecursivelyNoFollow(userDir.resolve(String.valueOf(project.getId())));
                WorkspaceFileSupport.deleteRecursivelyNoFollow(userDir.resolve(project.getId() + ".import"));
                LocalDateTime updateNow = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
                int updated = projectMapper.markPurgeDone(project.getId(), grant.token(), updateNow);
                if (updated == 0) {
                    log.debug("Skip mark project purge done because ownership changed projectId={}",
                            project.getId());
                }
            } catch (IOException | RuntimeException e) {
                int attempts = (project.getDataPurgeAttempts() == null ? 0 : project.getDataPurgeAttempts()) + 1;
                Duration backoff = purgeBackoff(attempts);
                LocalDateTime failNow = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
                LocalDateTime nextAt = failNow.plus(backoff);
                String summary = WorkspaceFileSupport.sanitizeSummary(
                        e.getClass().getSimpleName() + ": " + e.getMessage());
                log.warn("Project data purge failed projectId={} attempts={} nextAt={} summary={}",
                        project.getId(), attempts, nextAt, summary, e);
                try {
                    int updated = projectMapper.markPurgeFailed(project.getId(), grant.token(), attempts, nextAt,
                            summary, failNow);
                    if (updated == 0) {
                        log.debug("Skip mark project purge failed because ownership changed projectId={}",
                                project.getId());
                    }
                } catch (RuntimeException updateFailure) {
                    log.error("Failed to persist project purge failure projectId={}", project.getId(),
                            updateFailure);
                }
            }
            processed++;
        }
        return processed;
    }

    private static Duration purgeBackoff(int attempts) {
        return switch (attempts) {
            case 1 -> Duration.ofMinutes(1);
            case 2 -> Duration.ofMinutes(5);
            case 3 -> Duration.ofMinutes(30);
            case 4 -> Duration.ofHours(2);
            default -> Duration.ofHours(6);
        };
    }

    private AiProject requireOwnedProject(Long ownerUserId, Long projectId) {
        if (ownerUserId == null || ownerUserId <= 0) {
            throw new BusinessException(ErrorCode.NOT_LOGGED_IN);
        }
        AiProject project = projectId == null ? null : projectMapper.selectById(projectId);
        if (project == null) {
            throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND);
        }
        AiWorkspace workspace = workspaceMapper.selectById(project.getWorkspaceId());
        if (workspace == null || !ownerUserId.equals(workspace.getOwnerUserId())) {
            throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND);
        }
        return project;
    }

    private ProjectDetail toDetail(AiProject project) {
        long sessionCount = sessionMapper.selectCount(new LambdaQueryWrapper<AiSession>()
                .eq(AiSession::getProjectId, project.getId()));
        AiSession active = sessionMapper.selectOne(new LambdaQueryWrapper<AiSession>()
                .select(AiSession::getId)
                .eq(AiSession::getProjectId, project.getId())
                .eq(AiSession::getStatus, SessionStatus.ACTIVE)
                .last("LIMIT 1"));
        return toDetail(project, sessionCount, active == null ? null : active.getId());
    }

    private ProjectDetail toDetail(AiProject project, long sessionCount, Long activeSessionId) {
        int errorCode = project.getInitErrorCode() == null ? 0 : project.getInitErrorCode();
        return converter.toProjectDetail(project, sessionCount, activeSessionId, localizedInitError(errorCode));
    }

    private String localizedInitError(int errorCode) {
        if (errorCode == 0) {
            return "";
        }
        ErrorCode matched = ErrorCode.ofCode(errorCode);
        if (matched == null) {
            return "";
        }
        return messageHelper.get(matched);
    }

    private Map<Long, Long> countSessionsByProjects(List<Long> projectIds) {
        if (projectIds == null || projectIds.isEmpty()) {
            return Map.of();
        }
        List<AiSession> sessions = sessionMapper.selectList(new LambdaQueryWrapper<AiSession>()
                .select(AiSession::getProjectId)
                .in(AiSession::getProjectId, projectIds));
        Map<Long, Long> counts = new HashMap<>();
        for (AiSession session : sessions) {
            counts.merge(session.getProjectId(), 1L, Long::sum);
        }
        return counts;
    }

    private Path rootPath() {
        return Path.of(workspaceProperties.root()).toAbsolutePath().normalize();
    }

    private void cleanupImportDir(Path importDir) {
        if (importDir == null) {
            return;
        }
        try {
            WorkspaceFileSupport.deleteRecursivelyNoFollow(importDir);
        } catch (IOException e) {
            log.warn("Failed to cleanup project import staging path={}", importDir, e);
        }
    }
}

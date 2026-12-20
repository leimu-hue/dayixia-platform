package com.dayixia.ai.workspace.impl;

import com.dayixia.ai.tool.sandbox.Sandbox;
import com.dayixia.ai.tool.sandbox.SandboxResolver;
import com.dayixia.ai.workspace.api.ProjectFileService;
import com.dayixia.ai.workspace.api.model.FileNode;
import com.dayixia.ai.workspace.api.model.RawFileContent;
import com.dayixia.ai.workspace.api.model.TextPreview;
import com.dayixia.ai.workspace.config.ProjectProperties;
import com.dayixia.ai.workspace.entity.AiProject;
import com.dayixia.ai.workspace.entity.AiWorkspace;
import com.dayixia.ai.workspace.mapper.AiProjectMapper;
import com.dayixia.ai.workspace.mapper.AiWorkspaceMapper;
import com.dayixia.ai.workspace.service.ProjectDataSizeChecker;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.common.mapping.MappingSupport;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 项目文件只读浏览实现：所有路径经项目沙箱解析，不跟随符号链接。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProjectFileServiceImpl implements ProjectFileService {

    private final AiProjectMapper projectMapper;
    private final AiWorkspaceMapper workspaceMapper;
    private final SandboxResolver sandboxResolver;
    private final ProjectProperties properties;
    private final ProjectDataSizeChecker sizeChecker;

    @Override
    public List<FileNode> list(Long ownerUserId, Long projectId, String path) {
        Sandbox sandbox = requireOwnedSandbox(ownerUserId, projectId);
        Path target = resolve(sandbox, path);
        if (!Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            return List.of();
        }
        if (Files.isSymbolicLink(target) || !Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "path");
        }
        List<FileNode> nodes = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(target)) {
            for (Path entry : stream) {
                if (Files.isSymbolicLink(entry)) {
                    continue;
                }
                boolean directory = Files.isDirectory(entry, LinkOption.NOFOLLOW_LINKS);
                boolean regular = Files.isRegularFile(entry, LinkOption.NOFOLLOW_LINKS);
                if (!directory && !regular) {
                    continue;
                }
                BasicFileAttributes attrs = Files.readAttributes(entry, BasicFileAttributes.class,
                        LinkOption.NOFOLLOW_LINKS);
                long size = regular ? attrs.size() : 0L;
                LocalDateTime modified = LocalDateTime.ofInstant(
                        Instant.ofEpochMilli(attrs.lastModifiedTime().toMillis()), ZoneId.systemDefault());
                Path fileName = entry.getFileName();
                nodes.add(new FileNode(
                        fileName == null ? "" : fileName.toString(),
                        sandbox.relativize(entry),
                        directory ? "DIR" : "FILE",
                        size,
                        MappingSupport.TIME_FORMATTER.format(modified)));
            }
        } catch (IOException e) {
            log.error("Failed to list project directory projectId={} path={}", projectId, path, e);
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
        nodes.sort(Comparator.comparing((FileNode node) -> "DIR".equals(node.type()) ? 0 : 1)
                .thenComparing(FileNode::name));
        return List.copyOf(nodes);
    }

    @Override
    public TextPreview readText(Long ownerUserId, Long projectId, String path) {
        if (path == null || path.isBlank()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "path");
        }
        Sandbox sandbox = requireOwnedSandbox(ownerUserId, projectId);
        Path target = resolve(sandbox, path);
        if (!Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new BusinessException(ErrorCode.PROJECT_FILE_NOT_FOUND);
        }
        if (Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new BusinessException(ErrorCode.PROJECT_FILE_UNSUPPORTED);
        }
        String extension = extensionOf(target);
        if (!properties.file().textExtensions().contains(extension)) {
            throw new BusinessException(ErrorCode.PROJECT_FILE_UNSUPPORTED);
        }
        if (Files.isSymbolicLink(target) || !Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new BusinessException(ErrorCode.PROJECT_FILE_UNSUPPORTED);
        }
        try {
            long size = Files.size(target);
            if (size > properties.file().maxTextBytes()) {
                throw new BusinessException(ErrorCode.PROJECT_FILE_TOO_LARGE);
            }
            byte[] bytes = Files.readAllBytes(target);
            String content;
            try {
                content = StandardCharsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(bytes)).toString();
            } catch (CharacterCodingException e) {
                throw new BusinessException(ErrorCode.PROJECT_FILE_UNSUPPORTED, e);
            }
            return new TextPreview(sandbox.relativize(target), content, false);
        } catch (IOException e) {
            log.error("Failed to read project text file projectId={} path={}", projectId, path, e);
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
    }

    @Override
    public RawFileContent readRaw(Long ownerUserId, Long projectId, String path) {
        if (path == null || path.isBlank()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "path");
        }
        Sandbox sandbox = requireOwnedSandbox(ownerUserId, projectId);
        Path target = resolve(sandbox, path);
        if (!Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new BusinessException(ErrorCode.PROJECT_FILE_NOT_FOUND);
        }
        if (Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new BusinessException(ErrorCode.PROJECT_FILE_UNSUPPORTED);
        }
        String extension = extensionOf(target);
        if (!properties.file().imageExtensions().contains(extension)) {
            throw new BusinessException(ErrorCode.PROJECT_FILE_UNSUPPORTED);
        }
        if (Files.isSymbolicLink(target) || !Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new BusinessException(ErrorCode.PROJECT_FILE_UNSUPPORTED);
        }
        try {
            InputStream stream = Files.newInputStream(target, StandardOpenOption.READ,
                    LinkOption.NOFOLLOW_LINKS);
            return new RawFileContent(stream, contentTypeOf(extension));
        } catch (IOException e) {
            log.error("Failed to open project image file projectId={} path={}", projectId, path, e);
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
    }

    @Override
    public void assertWithinLimit(Long ownerUserId, Long projectId) {
        Sandbox sandbox = requireOwnedSandbox(ownerUserId, projectId);
        sizeChecker.assertWithinLimit(sandbox.root(), properties.quota().maxDataBytes());
    }

    private Sandbox requireOwnedSandbox(Long ownerUserId, Long projectId) {
        AiProject project = projectId == null ? null : projectMapper.selectById(projectId);
        if (project == null) {
            throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND);
        }
        AiWorkspace workspace = workspaceMapper.selectById(project.getWorkspaceId());
        if (workspace == null || ownerUserId == null || !ownerUserId.equals(workspace.getOwnerUserId())) {
            throw new BusinessException(ErrorCode.PROJECT_NOT_FOUND);
        }
        try {
            return sandboxResolver.resolve(ownerUserId, projectId);
        } catch (BusinessException e) {
            if (e.getErrorCode() == ErrorCode.AGENT_WORKSPACE_PATH_INVALID) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "path");
            }
            throw e;
        }
    }

    private Path resolve(Sandbox sandbox, String path) {
        try {
            return sandbox.resolve(path);
        } catch (BusinessException e) {
            if (e.getErrorCode() == ErrorCode.AGENT_WORKSPACE_PATH_INVALID) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "path");
            }
            throw e;
        }
    }

    private static String extensionOf(Path path) {
        Path name = path.getFileName();
        if (name == null) {
            return "";
        }
        String filename = name.toString();
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String contentTypeOf(String extension) {
        return switch (extension) {
            case "png" -> "image/png";
            case "jpg", "jpeg" -> "image/jpeg";
            case "gif" -> "image/gif";
            case "webp" -> "image/webp";
            default -> "application/octet-stream";
        };
    }
}

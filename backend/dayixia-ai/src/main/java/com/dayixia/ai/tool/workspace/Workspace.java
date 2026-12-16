package com.dayixia.ai.tool.workspace;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.regex.Pattern;

/**
 * 会话工作区：路径固定为 {@code {root}/{userId}/{sessionId}}，模型只能传相对路径。
 *
 * <p>所有路径解析都限制在当前会话根内：拒绝绝对路径、盘符、反斜杠、NUL、{@code .}、
 * {@code ..} 与空段；已存在的路径逐段检查符号链接，再用真实路径校验归属。
 */
@Slf4j
public final class Workspace {

    private static final Pattern DRIVE_LETTER = Pattern.compile("^[A-Za-z]:.*");
    private static final int MAX_RELATIVE_PATH_LENGTH = 1024;

    private final Long userId;
    private final String sessionId;
    private final Path root;
    private final Path workspaceRoot;

    public Workspace(Long userId, String sessionId, Path root) {
        this(userId, sessionId, root, root);
    }

    public Workspace(Long userId, String sessionId, Path root, Path workspaceRoot) {
        this.userId = userId;
        this.sessionId = sessionId;
        this.root = root;
        this.workspaceRoot = workspaceRoot;
    }

    /**
     * 解析相对路径为会话根内的绝对路径。
     *
     * @param relativePath 相对会话根的路径，空串或 {@code .} 表示会话根
     * @return 会话根内的绝对路径
     * @throws BusinessException 路径非法、越界或经过符号链接
     */
    public Path resolve(String relativePath) {
        String raw = relativePath == null ? "" : relativePath.trim();
        if (raw.length() > MAX_RELATIVE_PATH_LENGTH) {
            throw invalidPath(raw);
        }
        if (raw.isEmpty()) {
            verifyNoSymlink(root);
            verifyInRoot(root);
            return root;
        }
        if (raw.startsWith("/") || raw.indexOf('\\') >= 0 || raw.indexOf('\0') >= 0
                || DRIVE_LETTER.matcher(raw).matches()) {
            throw invalidPath(raw);
        }
        Path resolved = root;
        for (String segment : raw.split("/", -1)) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
                throw invalidPath(raw);
            }
            resolved = resolved.resolve(segment);
        }
        resolved = resolved.normalize();
        if (!resolved.startsWith(root)) {
            throw invalidPath(raw);
        }
        verifyNoSymlink(resolved);
        verifyInRoot(resolved);
        return resolved;
    }

    /**
     * 会话根。
     *
     * @return 会话根路径
     */
    public Path root() {
        return root;
    }

    /**
     * 会话根内的路径转相对形式，统一使用 {@code /} 分隔。
     *
     * @param path 会话根内的路径
     * @return 相对会话根的路径
     */
    public String relativize(Path path) {
        return root.relativize(path).toString().replace('\\', '/');
    }

    /**
     * 创建会话根目录，由写操作按需调用。
     *
     * @throws BusinessException 目录创建失败
     */
    public void ensureRoot() {
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            log.error("Failed to create workspace directory userId={} sessionId={}", userId, sessionId, e);
            throw new BusinessException(ErrorCode.AGENT_WORKSPACE_ERROR, e);
        }
    }

    /**
     * 判断路径是否在会话根内且不存在符号链接。
     *
     * @param path 待检查路径
     * @return 安全时为 true
     */
    public boolean isSafe(Path path) {
        try {
            verifyNoSymlink(path);
            verifyInRoot(path);
            return true;
        } catch (BusinessException e) {
            return false;
        }
    }

    private void verifyNoSymlink(Path target) {
        Path normalizedTarget = target.normalize();
        if (!normalizedTarget.startsWith(workspaceRoot)) {
            throw invalidPath(target.toString());
        }
        // 从全局工作区根逐段检查到目标：覆盖会话目录层级，拒绝任何已存在符号链接
        Path current = workspaceRoot;
        for (Path segment : workspaceRoot.relativize(normalizedTarget)) {
            current = current.resolve(segment);
            if (Files.exists(current, LinkOption.NOFOLLOW_LINKS) && Files.isSymbolicLink(current)) {
                throw invalidPath(target.toString());
            }
        }
    }

    private void verifyInRoot(Path target) {
        try {
            Path base = realPath(root);
            Path real = realPath(target);
            if (!real.startsWith(base)) {
                throw invalidPath(target.toString());
            }
        } catch (IOException e) {
            log.error("Failed to resolve workspace path userId={} sessionId={}", userId, sessionId, e);
            throw new BusinessException(ErrorCode.AGENT_WORKSPACE_ERROR, e);
        }
    }

    /**
     * 计算路径的真实形态：最近存在的祖先取真实路径，并拼回尚未创建的后缀。
     */
    private Path realPath(Path path) throws IOException {
        Path existing = path;
        Path suffix = null;
        while (existing != null && !Files.exists(existing, LinkOption.NOFOLLOW_LINKS)) {
            Path name = existing.getFileName();
            suffix = suffix == null ? name : name.resolve(suffix);
            existing = existing.getParent();
        }
        if (existing == null) {
            return path;
        }
        Path real = existing.toRealPath();
        return suffix == null ? real : real.resolve(suffix);
    }

    private BusinessException invalidPath(String path) {
        log.warn("Rejected workspace path userId={} sessionId={} path={}", userId, sessionId, path);
        return new BusinessException(ErrorCode.AGENT_WORKSPACE_PATH_INVALID);
    }
}

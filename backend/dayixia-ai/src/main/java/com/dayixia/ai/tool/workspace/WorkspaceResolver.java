package com.dayixia.ai.tool.workspace;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

/**
 * 会话工作区构造器：由服务端按登录用户与会话 ID 构造 {@code {root}/{userId}/{sessionId}}。
 *
 * <p>模型不能传入用户 ID、会话 ID 或绝对路径；本类只在服务端调用。
 */
@Slf4j
public final class WorkspaceResolver {

    private static final Pattern SESSION_ID = Pattern.compile("^[A-Za-z0-9_-]{1,64}$");

    private final Path root;

    public WorkspaceResolver(String root) {
        this.root = Path.of(root).toAbsolutePath().normalize();
    }

    /**
     * 构造会话工作区，只创建根目录，不创建会话目录。
     *
     * @param userId    登录用户 ID，必须为正整数
     * @param sessionId 服务端生成的会话 ID
     * @return 会话工作区
     * @throws BusinessException 用户 ID / 会话 ID 非法或根目录不可用
     */
    public Workspace resolve(Long userId, String sessionId) {
        if (userId == null || userId <= 0) {
            throw new BusinessException(ErrorCode.AGENT_WORKSPACE_PATH_INVALID);
        }
        if (sessionId == null || !SESSION_ID.matcher(sessionId).matches()) {
            throw new BusinessException(ErrorCode.AGENT_WORKSPACE_PATH_INVALID);
        }
        Path sessionRoot = root.resolve(String.valueOf(userId)).resolve(sessionId).normalize();
        if (!sessionRoot.startsWith(root)) {
            throw new BusinessException(ErrorCode.AGENT_WORKSPACE_PATH_INVALID);
        }
        try {
            Files.createDirectories(root);
            if (!Files.isDirectory(root) || !Files.isWritable(root)) {
                throw new BusinessException(ErrorCode.AGENT_WORKSPACE_ERROR);
            }
        } catch (IOException e) {
            log.error("Failed to prepare workspace root", e);
            throw new BusinessException(ErrorCode.AGENT_WORKSPACE_ERROR, e);
        }
        return new Workspace(userId, sessionId, sessionRoot, root);
    }
}

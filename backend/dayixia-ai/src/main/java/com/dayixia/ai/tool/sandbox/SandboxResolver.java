package com.dayixia.ai.tool.sandbox;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 项目沙箱构造器：由服务端按登录用户与项目 ID 构造 {@code {root}/{userId}/{projectId}}。
 *
 * <p>模型不能传入用户 ID、项目 ID 或绝对路径；本类只在服务端调用。
 */
@Slf4j
public final class SandboxResolver {

    private final Path root;

    /**
     * 构造项目沙箱解析器。
     *
     * @param root 沙箱根目录
     */
    public SandboxResolver(String root) {
        this.root = Path.of(root).toAbsolutePath().normalize();
    }

    /**
     * 构造项目沙箱，懒创建沙箱根与项目目录。
     *
     * @param userId    登录用户 ID，必须为正整数
     * @param projectId 项目 ID，必须为正整数
     * @return 项目沙箱
     * @throws BusinessException 用户 ID / 项目 ID 非法或根目录不可用
     */
    public Sandbox resolve(Long userId, Long projectId) {
        if (userId == null || userId <= 0) {
            throw new BusinessException(ErrorCode.AGENT_WORKSPACE_PATH_INVALID);
        }
        if (projectId == null || projectId <= 0) {
            throw new BusinessException(ErrorCode.AGENT_WORKSPACE_PATH_INVALID);
        }
        Path projectRoot = root.resolve(String.valueOf(userId)).resolve(String.valueOf(projectId)).normalize();
        if (!projectRoot.startsWith(root)) {
            throw new BusinessException(ErrorCode.AGENT_WORKSPACE_PATH_INVALID);
        }
        try {
            Files.createDirectories(root);
            Files.createDirectories(projectRoot);
            if (!Files.isDirectory(root) || !Files.isWritable(root)) {
                throw new BusinessException(ErrorCode.AGENT_WORKSPACE_ERROR);
            }
        } catch (IOException e) {
            log.error("Failed to prepare sandbox root", e);
            throw new BusinessException(ErrorCode.AGENT_WORKSPACE_ERROR, e);
        }
        return new Sandbox(userId, projectId, projectRoot, root);
    }
}

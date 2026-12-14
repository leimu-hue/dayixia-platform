package com.dayixia.ai.tool.support;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.nio.file.*;
import java.util.UUID;

/**
 * 原子写入：同目录临时文件 + 原子替换，避免写到一半留下半截文件。
 */
@Slf4j
public final class AtomicFileWriter {

    private AtomicFileWriter() {
    }

    /**
     * 原子写入目标文件，自动创建父目录。
     *
     * @param target  目标路径（已由 workspace 校验）
     * @param content 文件字节
     * @throws BusinessException 目标为符号链接或写入失败
     */
    public static void write(Path target, byte[] content) {
        Path parent = target.getParent();
        Path tmp = null;
        try {
            Files.createDirectories(parent);
            if (Files.exists(target, LinkOption.NOFOLLOW_LINKS) && Files.isSymbolicLink(target)) {
                throw new BusinessException(ErrorCode.AGENT_WORKSPACE_PATH_INVALID);
            }
            tmp = parent.resolve(".tmp-" + UUID.randomUUID());
            Files.write(tmp, content);
            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                log.warn("Atomic move not supported, fallback to replace existing target={}", target.getFileName());
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            tmp = null;
        } catch (BusinessException e) {
            throw e;
        } catch (IOException e) {
            log.error("Failed to write workspace file target={}", target.getFileName(), e);
            throw new BusinessException(ErrorCode.AGENT_WORKSPACE_ERROR, e);
        } finally {
            deleteQuietly(tmp);
        }
    }

    private static void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.warn("Failed to delete temporary workspace file path={}", path.getFileName(), e);
        }
    }
}

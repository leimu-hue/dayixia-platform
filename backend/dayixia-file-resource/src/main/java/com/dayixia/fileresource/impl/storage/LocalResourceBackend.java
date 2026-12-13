package com.dayixia.fileresource.impl.storage;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.fileresource.api.enums.StoreType;
import com.dayixia.fileresource.config.FileResourceProperties;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * 本地磁盘资源后端，拒绝越界路径与符号链接。
 */
@Component
public class LocalResourceBackend implements ResourceBackend {

    private final Path root;

    public LocalResourceBackend(FileResourceProperties properties) {
        this.root = properties.local().rootPath();
        try {
            Files.createDirectories(root);
            if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) {
                throw new IllegalStateException("File resource root must be a directory");
            }
            if (!Files.isWritable(root)) {
                throw new IllegalStateException("File resource root must be writable");
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot prepare file resource root", e);
        }
    }

    @Override
    public String type() {
        return StoreType.LOCAL.code();
    }

    @Override
    public OutputStream openWrite(String storageKey) {
        Path target = resolve(storageKey);
        try {
            Files.createDirectories(target.getParent());
            requireSafeParent(target);
            return Files.newOutputStream(target, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE,
                    LinkOption.NOFOLLOW_LINKS);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
    }

    @Override
    public InputStream open(String storageKey) {
        Path target = resolve(storageKey);
        requireSafeParent(target);
        if (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new BusinessException(ErrorCode.FILE_NOT_FOUND);
        }
        try {
            return Files.newInputStream(target);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
    }

    @Override
    public void delete(String storageKey) {
        Path target = resolve(storageKey);
        requireSafeParentIfPresent(target);
        try {
            Files.deleteIfExists(target);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
    }

    @Override
    public long size(String storageKey) {
        Path target = resolve(storageKey);
        requireSafeParent(target);
        if (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new BusinessException(ErrorCode.FILE_NOT_FOUND);
        }
        try {
            return Files.size(target);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
    }

    private Path resolve(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "storageKey");
        }
        Path relative = Path.of(storageKey);
        if (relative.isAbsolute()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "storageKey");
        }
        Path target = root.resolve(relative).normalize();
        if (!target.startsWith(root) || target.equals(root)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "storageKey");
        }
        return target;
    }

    private void requireSafeParent(Path target) {
        requireSafeParentIfPresent(target);
        if (!Files.exists(target.getParent(), LinkOption.NOFOLLOW_LINKS)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "storageKey");
        }
    }

    private void requireSafeParentIfPresent(Path target) {
        Path parent = target.getParent();
        if (!Files.exists(parent, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try {
            Path realRoot = root.toRealPath();
            Path realParent = parent.toRealPath();
            if (!realParent.startsWith(realRoot)) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "storageKey");
            }
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
    }
}

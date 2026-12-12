package com.dayixia.fileresource.impl.storage;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.fileresource.api.ResourceStore;
import com.dayixia.fileresource.api.enums.CleanupReason;
import com.dayixia.fileresource.api.enums.CleanupStatus;
import com.dayixia.fileresource.api.model.ResourceMetadata;
import com.dayixia.fileresource.api.model.ResourceRef;
import com.dayixia.fileresource.config.FileResourceProperties;
import com.dayixia.fileresource.entity.FileResourceCleanup;
import com.dayixia.fileresource.mapper.FileResourceCleanupMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class LocalResourceStore implements ResourceStore {

    private static final int BUFFER_SIZE = 8192;
    private static final String STORE_TYPE = "LOCAL";

    private final FileResourceProperties properties;
    private final FileResourceCleanupMapper cleanupMapper;

    @Override
    public ResourceRef save(InputStream content, ResourceMetadata metadata) {
        if (content == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "content");
        }
        ResourceMetadata actualMetadata = metadata == null ? ResourceMetadata.empty() : metadata;
        Path root = properties.local().rootPath();
        ResourceRef ref = new ResourceRef(UUID.randomUUID().toString().replace("-", ""));
        Path temporary = root.resolve("." + UUID.randomUUID() + ".tmp");
        Path target = pathOf(root, ref);
        try {
            Files.createDirectories(root);
            long copied = copy(content, temporary);
            if (actualMetadata.contentLength() != null && copied != actualMetadata.contentLength()) {
                throw new IOException("Resource length does not match metadata");
            }
            moveIntoPlace(temporary, target);
            return ref;
        } catch (IOException e) {
            deleteTemporary(temporary, e);
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        } catch (RuntimeException e) {
            deleteTemporary(temporary, e);
            throw e;
        }
    }

    @Override
    public InputStream openRead(ResourceRef resourceRef) {
        Path target = pathOf(resourceRef);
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
    @Transactional
    public void requestDelete(ResourceRef resourceRef, CleanupReason reason) {
        if (resourceRef == null || reason == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "resource");
        }
        FileResourceCleanup existing = cleanupMapper.selectOne(Wrappers.<FileResourceCleanup>lambdaQuery()
                .eq(FileResourceCleanup::getStoreType, STORE_TYPE)
                .eq(FileResourceCleanup::getResourceRef, resourceRef.value()));
        if (existing != null) {
            return;
        }
        FileResourceCleanup task = new FileResourceCleanup();
        task.setResourceRef(resourceRef.value());
        task.setStoreType(STORE_TYPE);
        task.setReason(reason.name());
        task.setStatus(CleanupStatus.PENDING);
        task.setAttempts(0);
        task.setNextAttemptAt(java.time.LocalDateTime.now());
        task.setLastError("");
        task.setDeleted(0);
        try {
            cleanupMapper.insert(task);
        } catch (DuplicateKeyException e) {
            FileResourceCleanup duplicate = cleanupMapper.selectOne(Wrappers.<FileResourceCleanup>lambdaQuery()
                    .eq(FileResourceCleanup::getStoreType, STORE_TYPE)
                    .eq(FileResourceCleanup::getResourceRef, resourceRef.value()));
            if (duplicate == null) {
                throw e;
            }
            log.debug("File resource cleanup already registered ref={}", resourceRef);
        }
    }

    public void delete(ResourceRef resourceRef) {
        Path target = pathOf(resourceRef);
        try {
            Files.deleteIfExists(target);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
    }

    private static long copy(InputStream input, Path target) throws IOException {
        long total = 0;
        byte[] buffer = new byte[BUFFER_SIZE];
        try (OutputStream output = Files.newOutputStream(target)) {
            int read;
            while ((read = input.read(buffer)) != -1) {
                if (read == 0) {
                    continue;
                }
                total += read;
                output.write(buffer, 0, read);
            }
        }
        return total;
    }

    private static void moveIntoPlace(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(source, target);
        }
    }

    private static Path pathOf(Path root, ResourceRef resourceRef) {
        if (resourceRef == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "resourceRef");
        }
        Path target = root.resolve(resourceRef.value()).normalize();
        if (!target.startsWith(root) || target.equals(root)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "resourceRef");
        }
        return target;
    }

    private Path pathOf(ResourceRef resourceRef) {
        return pathOf(properties.local().rootPath(), resourceRef);
    }

    private static void deleteTemporary(Path temporary, Exception original) {
        try {
            Files.deleteIfExists(temporary);
        } catch (IOException cleanupError) {
            original.addSuppressed(cleanupError);
        }
    }
}

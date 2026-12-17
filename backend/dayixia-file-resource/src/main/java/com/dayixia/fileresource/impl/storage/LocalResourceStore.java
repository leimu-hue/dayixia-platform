package com.dayixia.fileresource.impl.storage;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.OperatorProvider;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.common.tx.TransactionHelper;
import com.dayixia.fileresource.api.ResourceStore;
import com.dayixia.fileresource.api.enums.CleanupReason;
import com.dayixia.fileresource.api.enums.ResourceStatus;
import com.dayixia.fileresource.api.enums.StoreType;
import com.dayixia.fileresource.api.model.ResourceDraft;
import com.dayixia.fileresource.api.model.ResourceLocation;
import com.dayixia.fileresource.api.model.ResourceMetadata;
import com.dayixia.fileresource.config.FileResourceProperties;
import com.dayixia.fileresource.entity.FileResource;
import com.dayixia.fileresource.mapper.FileResourceMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * 文件资源登记、状态流转与存储后端分派。
 */
@Component
@Slf4j
public class LocalResourceStore implements ResourceStore {

    private static final DateTimeFormatter DATE_PATH = DateTimeFormatter.ofPattern("yyyy/MM/dd");
    private static final String DEFAULT_CONTENT_TYPE = "application/octet-stream";

    private final FileResourceProperties properties;
    private final FileResourceMapper resourceMapper;
    private final Map<String, ResourceBackend> resourceBackends;
    private final TransactionHelper transactionHelper;
    private final OperatorProvider operatorProvider;

    public LocalResourceStore(FileResourceProperties properties, FileResourceMapper resourceMapper,
                              List<ResourceBackend> resourceBackends,
                              TransactionHelper transactionHelper,
                              OperatorProvider operatorProvider) {
        this.properties = properties;
        this.resourceMapper = resourceMapper;
        this.resourceBackends = indexBackends(resourceBackends);
        this.transactionHelper = transactionHelper;
        this.operatorProvider = operatorProvider;
    }

    private static String normalizeContentType(String contentType) {
        return contentType == null || contentType.isBlank() ? DEFAULT_CONTENT_TYPE : contentType.trim();
    }

    private static Map<String, ResourceBackend> indexBackends(List<ResourceBackend> backends) {
        Map<String, ResourceBackend> indexed = new HashMap<>();
        for (ResourceBackend backend : backends) {
            if (indexed.putIfAbsent(backend.type(), backend) != null) {
                throw new IllegalStateException("Duplicate file resource backend type: " + backend.type());
            }
        }
        return indexed;
    }

    @Override
    public ResourceDraft begin(ResourceLocation location, ResourceMetadata metadata) {
        if (location == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "location");
        }
        ResourceMetadata actualMetadata = metadata == null ? ResourceMetadata.empty() : metadata;
        FileResource resource = transactionHelper.executeInTransaction(() -> register(location, actualMetadata));
        if (resource == null) {
            throw new BusinessException(ErrorCode.SYSTEM_BUSY);
        }
        String storageKey = resource.getStorageKey();
        try {
            OutputStream output = backend(resource.getStoreType()).openWrite(storageKey);
            return new LocalResourceDraft(resource.getId(), actualMetadata, output);
        } catch (RuntimeException e) {
            markDeletedSafely(resource.getId(), CleanupReason.COMPENSATION, e);
            throw e;
        }
    }

    @Override
    public Long commit(ResourceDraft resourceDraft) {
        LocalResourceDraft draft = requireDraft(resourceDraft);
        if (!draft.isClosed()) {
            abort(draft);
            throw new BusinessException(ErrorCode.SYSTEM_BUSY);
        }
        FileResource resource = resourceMapper.selectById(draft.resourceId());
        if (resource == null || resource.getStatus() != ResourceStatus.WRITING) {
            abort(draft);
            throw new BusinessException(ErrorCode.FILE_NOT_FOUND);
        }
        try {
            long actualSize = backend(resource.getStoreType()).size(resource.getStorageKey());
            Long declaredLength = draft.metadata().contentLength();
            if (declaredLength != null && declaredLength != actualSize) {
                throw new BusinessException(ErrorCode.SYSTEM_BUSY);
            }
            Long operatorId = currentOperatorId();
            int updated = transactionHelper.executeInTransaction(() ->
                    resourceMapper.markActive(resource.getId(), actualSize, LocalDateTime.now(), operatorId));
            if (updated == 0) {
                throw new BusinessException(ErrorCode.SYSTEM_BUSY);
            }
            return resource.getId();
        } catch (RuntimeException e) {
            abort(draft);
            throw e;
        }
    }

    @Override
    public void abort(ResourceDraft resourceDraft) {
        if (!(resourceDraft instanceof LocalResourceDraft draft)) {
            return;
        }
        try {
            draft.closeOutput();
        } catch (IOException | RuntimeException e) {
            log.warn("Failed to close file resource draft resourceId={}", draft.resourceId(), e);
        }
        try {
            FileResource resource = resourceMapper.selectById(draft.resourceId());
            if (resource == null || resource.getStatus() != ResourceStatus.WRITING
                    || resource.getStorageKey() == null || resource.getStorageKey().isBlank()) {
                return;
            }
            backend(resource.getStoreType()).delete(resource.getStorageKey());
            markDeleted(draft.resourceId(), CleanupReason.COMPENSATION);
        } catch (RuntimeException e) {
            log.warn("Failed to remove aborted file resource resourceId={}", draft.resourceId(), e);
        }
    }

    @Override
    public InputStream openRead(Long resourceId) {
        FileResource resource = requireActive(resourceId);
        return backend(resource.getStoreType()).open(resource.getStorageKey());
    }

    @Override
    public ResourceMetadata metadata(Long resourceId) {
        return metadata(resourceId, null);
    }

    @Override
    public ResourceMetadata metadata(Long resourceId, ResourceLocation expectedLocation) {
        FileResource resource = requireActive(resourceId, expectedLocation);
        return new ResourceMetadata(resource.getContentType(), resource.getSizeBytes());
    }

    @Override
    public boolean isOwnedBy(Long resourceId, Long userId, ResourceLocation expectedLocation) {
        if (userId == null || userId <= 0) {
            return false;
        }
        FileResource resource = requireActive(resourceId, expectedLocation);
        return Objects.equals(resource.getCreateUserId(), userId);
    }

    @Override
    public long sumSize(ResourceLocation location) {
        if (location == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "location");
        }
        return resourceMapper.sumSizeByRelativePath(location.relativePath());
    }

    @Override
    public void delete(Long resourceId, CleanupReason reason) {
        if (resourceId == null || resourceId <= 0 || reason == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "resource");
        }
        markDeleted(resourceId, reason);
    }

    private FileResource register(ResourceLocation location, ResourceMetadata metadata) {
        FileResource resource = new FileResource();
        resource.setRelativePath(location.relativePath());
        resource.setStoreType(StoreType.ofCode(properties.storeType()));
        resource.setStorageKey(".pending/" + UUID.randomUUID());
        resource.setContentType(normalizeContentType(metadata.contentType()));
        resource.setSizeBytes(0L);
        resource.setStatus(ResourceStatus.WRITING);
        resource.setReason(CleanupReason.OTHER);
        resource.setAttempts(0);
        resource.setNextAttemptAt(LocalDateTime.now());
        resource.setLastError("");
        resource.setDeleted(0);
        if (resourceMapper.insert(resource) != 1 || resource.getId() == null) {
            throw new BusinessException(ErrorCode.SYSTEM_BUSY);
        }
        String storageKey = location.relativePath() + "/" + DATE_PATH.format(LocalDate.now()) + "/" + resource.getId();
        resource.setStorageKey(storageKey);
        if (resourceMapper.updateById(resource) != 1) {
            throw new BusinessException(ErrorCode.SYSTEM_BUSY);
        }
        return resource;
    }

    private LocalResourceDraft requireDraft(ResourceDraft draft) {
        if (!(draft instanceof LocalResourceDraft resourceDraft)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "draft");
        }
        return resourceDraft;
    }

    private FileResource requireActive(Long resourceId) {
        return requireActive(resourceId, null);
    }

    private FileResource requireActive(Long resourceId, ResourceLocation expectedLocation) {
        if (resourceId == null || resourceId <= 0) {
            throw new BusinessException(ErrorCode.FILE_NOT_FOUND);
        }
        FileResource resource = resourceMapper.selectActive(resourceId);
        if (resource == null || (expectedLocation != null
                && !expectedLocation.relativePath().equals(resource.getRelativePath()))) {
            throw new BusinessException(ErrorCode.FILE_NOT_FOUND);
        }
        return resource;
    }

    private ResourceBackend backend(StoreType storeType) {
        if (storeType == null) {
            throw new BusinessException(ErrorCode.SYSTEM_BUSY);
        }
        return Optional.ofNullable(resourceBackends.get(storeType.code()))
                .orElseThrow(() -> new BusinessException(ErrorCode.SYSTEM_BUSY));
    }

    private Long currentOperatorId() {
        Long userId = operatorProvider.currentUserId();
        return userId == null ? 0L : userId;
    }

    private void markDeleted(Long resourceId, CleanupReason reason) {
        // 到期时间列是秒精度：带亚秒的 now 写入 MySQL datetime 会被进位到下一秒，当轮清理查不到
        resourceMapper.markDeleted(resourceId, reason, LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS),
                currentOperatorId());
    }

    private void markDeletedSafely(Long resourceId, CleanupReason reason, RuntimeException original) {
        try {
            markDeleted(resourceId, reason);
        } catch (RuntimeException e) {
            if (original != null) {
                original.addSuppressed(e);
            }
            log.warn("Failed to mark file resource for cleanup resourceId={}", resourceId, e);
        }
    }

}

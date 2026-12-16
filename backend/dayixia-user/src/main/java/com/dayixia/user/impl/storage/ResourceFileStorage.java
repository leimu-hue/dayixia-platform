package com.dayixia.user.impl.storage;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.common.file.ImageFileTypeUtils;
import com.dayixia.fileresource.api.ResourceStore;
import com.dayixia.fileresource.api.enums.CleanupReason;
import com.dayixia.fileresource.api.model.ResourceMetadata;
import com.dayixia.user.api.FileStorage;
import com.dayixia.user.api.model.AvatarContent;
import com.dayixia.user.config.UserFileProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

/**
 * 用户头像适配器，只处理头像规则，不接触物理存储位置。
 */
@Component
@RequiredArgsConstructor
public class ResourceFileStorage implements FileStorage {

    private static final int MAX_AVATAR_SIZE = 2 * 1024 * 1024;

    private final ResourceStore resourceStore;
    private final UserFileProperties properties;

    private static String suffixOf(String originalFilename) {
        String extension = StringUtils.getFilenameExtension(originalFilename);
        return extension == null ? "" : extension.toLowerCase(Locale.ROOT);
    }

    @Override
    public Long storeAvatar(String originalFilename, byte[] content) {
        String normalized = suffixOf(originalFilename);
        String declared = ImageFileTypeUtils.contentTypeForSuffix(normalized)
                .orElseThrow(() -> new BusinessException(ErrorCode.FILE_TYPE_NOT_SUPPORTED));
        if (content == null || content.length == 0 || content.length > MAX_AVATAR_SIZE) {
            throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
        }
        String detected = ImageFileTypeUtils.detectContentType(content)
                .orElseThrow(() -> new BusinessException(ErrorCode.FILE_TYPE_NOT_SUPPORTED));
        if (!declared.equals(detected)) {
            throw new BusinessException(ErrorCode.FILE_TYPE_NOT_SUPPORTED);
        }
        return resourceStore.save(properties.avatarLocation(), new ByteArrayInputStream(content),
                new ResourceMetadata(detected, (long) content.length));
    }

    @Override
    public AvatarContent loadAvatar(Long resourceId) {
        ResourceMetadata metadata = resourceStore.metadata(resourceId, properties.avatarLocation());
        if (metadata.contentLength() == null || metadata.contentLength() > MAX_AVATAR_SIZE
                || metadata.contentType() == null || !metadata.contentType().startsWith("image/")) {
            throw new BusinessException(ErrorCode.FILE_NOT_FOUND);
        }
        try (InputStream input = resourceStore.openRead(resourceId)) {
            byte[] content = input.readNBytes(MAX_AVATAR_SIZE + 1);
            if (content.length > MAX_AVATAR_SIZE) {
                throw new BusinessException(ErrorCode.FILE_NOT_FOUND);
            }
            return new AvatarContent(content, metadata.contentType());
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
    }

    @Override
    public String contentType(Long resourceId) {
        return resourceStore.metadata(resourceId, properties.avatarLocation()).contentType();
    }

    @Override
    public boolean isAvatarOwnedBy(Long resourceId, Long userId) {
        return resourceStore.isOwnedBy(resourceId, userId, properties.avatarLocation());
    }

    @Override
    public void requestDeleteAvatar(Long resourceId) {
        if (resourceId == null || resourceId <= 0) {
            return;
        }
        resourceStore.delete(resourceId, CleanupReason.USER_AVATAR);
    }
}

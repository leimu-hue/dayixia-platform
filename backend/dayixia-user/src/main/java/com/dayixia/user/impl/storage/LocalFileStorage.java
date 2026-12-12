package com.dayixia.user.impl.storage;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.fileresource.api.enums.CleanupReason;
import com.dayixia.fileresource.api.model.ResourceMetadata;
import com.dayixia.fileresource.api.model.ResourceRef;
import com.dayixia.fileresource.api.ResourceStore;
import com.dayixia.user.api.FileStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 头像适配器：只理解头像 URL 与类型，不接触具体存储位置。
 */
@Component
@RequiredArgsConstructor
public class LocalFileStorage implements FileStorage {

    private static final String AVATAR_URL_PREFIX = "/api/files/avatars/";
    private static final Set<String> ALLOWED_SUFFIXES = Set.of("jpg", "jpeg", "png", "webp");
    private static final Pattern AVATAR_FILENAME =
            Pattern.compile("([A-Za-z0-9_-]{22,64})\\.(jpg|jpeg|png|webp)");
    private static final int MAX_AVATAR_SIZE = 2 * 1024 * 1024;

    private final ResourceStore resourceStore;

    @Override
    public String storeAvatar(String suffix, byte[] content) {
        String normalized = suffix == null ? "" : suffix.toLowerCase(Locale.ROOT);
        if (!ALLOWED_SUFFIXES.contains(normalized)) {
            throw new BusinessException(ErrorCode.FILE_TYPE_NOT_SUPPORTED);
        }
        if (content == null || content.length == 0 || content.length > MAX_AVATAR_SIZE) {
            throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
        }
        try (InputStream input = new ByteArrayInputStream(content)) {
            ResourceRef ref = resourceStore.save(input,
                    new ResourceMetadata(contentType(normalized), (long) content.length));
            return AVATAR_URL_PREFIX + ref.value() + "." + normalized;
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
    }

    @Override
    public byte[] loadAvatar(String filename) {
        Matcher matcher = filename == null ? null : AVATAR_FILENAME.matcher(filename);
        if (matcher == null || !matcher.matches()) {
            throw new BusinessException(ErrorCode.FILE_NOT_FOUND);
        }
        ResourceRef ref = ResourceRef.fromString(matcher.group(1));
        try (InputStream input = resourceStore.openRead(ref)) {
            byte[] content = input.readNBytes(MAX_AVATAR_SIZE + 1);
            if (content.length > MAX_AVATAR_SIZE) {
                throw new BusinessException(ErrorCode.FILE_NOT_FOUND);
            }
            return content;
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
    }

    @Override
    public void requestDeleteAvatar(String avatarUrl) {
        if (avatarUrl == null || !avatarUrl.startsWith(AVATAR_URL_PREFIX)) {
            return;
        }
        Matcher matcher = AVATAR_FILENAME.matcher(avatarUrl.substring(AVATAR_URL_PREFIX.length()));
        if (!matcher.matches()) {
            return;
        }
        resourceStore.requestDelete(ResourceRef.fromString(matcher.group(1)), CleanupReason.USER_AVATAR);
    }

    private static String contentType(String suffix) {
        return switch (suffix) {
            case "png" -> "image/png";
            case "webp" -> "image/webp";
            default -> "image/jpeg";
        };
    }
}

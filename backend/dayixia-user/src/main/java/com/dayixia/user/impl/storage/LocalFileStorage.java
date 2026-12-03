package com.dayixia.user.impl.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import com.dayixia.common.BusinessException;
import com.dayixia.common.ErrorCode;
import com.dayixia.user.api.FileStorage;

import lombok.RequiredArgsConstructor;

/**
 * 本地磁盘头像存储实现。
 *
 * <p>文件名由服务端生成（UUID + 后缀），原始文件名不参与落盘路径；
 * 读取时文件名走白名单校验，防路径穿越与探测。
 */
@Component
@EnableConfigurationProperties(StorageProperties.class)
@RequiredArgsConstructor
public class LocalFileStorage implements FileStorage {

    /** 头像存储子目录与访问 URL 前缀。 */
    private static final String AVATAR_DIR = "avatars";
    private static final String AVATAR_URL_PREFIX = "/api/files/avatars/";

    /** 后缀与文件名白名单。 */
    private static final Set<String> ALLOWED_SUFFIXES = Set.of("jpg", "jpeg", "png", "webp");
    private static final Pattern AVATAR_FILENAME = Pattern.compile("[A-Za-z0-9]+\\.(jpg|jpeg|png|webp)");

    private final StorageProperties storageProperties;

    @Override
    public String storeAvatar(String suffix, byte[] content) {
        String normalized = suffix == null ? "" : suffix.toLowerCase(Locale.ROOT);
        if (!ALLOWED_SUFFIXES.contains(normalized)) {
            throw new BusinessException(ErrorCode.FILE_TYPE_NOT_SUPPORTED);
        }
        String filename = UUID.randomUUID().toString().replace("-", "") + "." + normalized;
        Path dir = avatarDir();
        try {
            Files.createDirectories(dir);
            Files.write(dir.resolve(filename), content);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
        return AVATAR_URL_PREFIX + filename;
    }

    @Override
    public byte[] loadAvatar(String filename) {
        if (filename == null || !AVATAR_FILENAME.matcher(filename).matches()) {
            // 文件名非法与缺失统一按文件不存在处理，不区分原因
            throw new BusinessException(ErrorCode.FILE_NOT_FOUND);
        }
        try {
            return Files.readAllBytes(avatarDir().resolve(filename));
        } catch (NoSuchFileException e) {
            throw new BusinessException(ErrorCode.FILE_NOT_FOUND, e);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
    }

    private Path avatarDir() {
        return Path.of(storageProperties.localRoot()).resolve(AVATAR_DIR);
    }
}

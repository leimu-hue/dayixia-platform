package com.dayixia.user.impl.storage;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.user.config.StorageProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 本地头像存储测试（对应测试计划 2.10 存储部分）。
 */
class LocalFileStorageTest {

    @TempDir
    Path tempDir;

    private LocalFileStorage fileStorage;

    @BeforeEach
    void setUp() {
        fileStorage = new LocalFileStorage(new StorageProperties(tempDir.toString()));
    }

    @Test
    void storeAvatar_generatesServerSideFilenameAndReturnsUrl() throws IOException {
        String url = fileStorage.storeAvatar("png", "image-bytes".getBytes(StandardCharsets.UTF_8));

        assertThat(url).matches("/api/files/avatars/[a-f0-9]{32}\\.png");
        String filename = url.substring(url.lastIndexOf('/') + 1);
        assertThat(Files.readAllBytes(tempDir.resolve("avatars").resolve(filename)))
                .isEqualTo("image-bytes".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void storeAvatar_unsupportedSuffix_rejected() {
        assertThatThrownBy(() -> fileStorage.storeAvatar("gif", new byte[]{1}))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FILE_TYPE_NOT_SUPPORTED));
    }

    @Test
    void loadAvatar_returnsStoredContent() {
        String url = fileStorage.storeAvatar("jpg", "image-bytes".getBytes(StandardCharsets.UTF_8));
        String filename = url.substring(url.lastIndexOf('/') + 1);

        assertThat(fileStorage.loadAvatar(filename))
                .isEqualTo("image-bytes".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void loadAvatar_pathTraversal_treatedAsNotFound() {
        assertThatThrownBy(() -> fileStorage.loadAvatar("../secret.png"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FILE_NOT_FOUND));
        assertThatThrownBy(() -> fileStorage.loadAvatar("sub/dir/a.png"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FILE_NOT_FOUND));
        assertThatThrownBy(() -> fileStorage.loadAvatar("a.txt"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FILE_NOT_FOUND));
    }

    @Test
    void loadAvatar_missingFile_treatedAsNotFound() {
        assertThatThrownBy(() -> fileStorage.loadAvatar("0123456789abcdef0123456789abcdef.png"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FILE_NOT_FOUND));
    }
}

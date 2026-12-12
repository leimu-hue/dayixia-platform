package com.dayixia.user.impl.storage;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.fileresource.api.enums.CleanupReason;
import com.dayixia.fileresource.api.model.ResourceMetadata;
import com.dayixia.fileresource.api.model.ResourceRef;
import com.dayixia.fileresource.api.ResourceStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LocalFileStorageTest {

    private static final String REF = "0123456789abcdef0123456789abcdef";

    private ResourceStore resourceStore;
    private LocalFileStorage fileStorage;
    private byte[] stored;

    @BeforeEach
    void setUp() throws Exception {
        resourceStore = mock(ResourceStore.class);
        fileStorage = new LocalFileStorage(resourceStore);
        when(resourceStore.save(any(InputStream.class), any(ResourceMetadata.class))).thenAnswer(invocation -> {
            try (InputStream input = invocation.getArgument(0)) {
                stored = input.readAllBytes();
            }
            return new ResourceRef(REF);
        });
        when(resourceStore.openRead(new ResourceRef(REF))).thenAnswer(invocation -> new ByteArrayInputStream(stored));
    }

    @Test
    void storeAvatar_returnsUrlWithOpaqueResourceReferenceAndPreservesContent() {
        byte[] content = "image-bytes".getBytes(java.nio.charset.StandardCharsets.UTF_8);

        String url = fileStorage.storeAvatar("png", content);

        assertThat(url).isEqualTo("/api/files/avatars/" + REF + ".png");
        assertThat(stored).containsExactly(content);
    }

    @Test
    void storeAvatar_unsupportedSuffix_rejectedWithoutSaving() {
        assertThatThrownBy(() -> fileStorage.storeAvatar("gif", new byte[]{1}))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FILE_TYPE_NOT_SUPPORTED));
    }

    @Test
    void loadAvatar_returnsStoredContent() {
        stored = "image-bytes".getBytes(java.nio.charset.StandardCharsets.UTF_8);

        assertThat(fileStorage.loadAvatar(REF + ".jpg")).containsExactly(stored);
    }

    @Test
    void loadAvatar_resourceNotFound_throwsFileNotFound() {
        doThrow(new BusinessException(ErrorCode.FILE_NOT_FOUND)).when(resourceStore).openRead(new ResourceRef(REF));

        assertThatThrownBy(() -> fileStorage.loadAvatar(REF + ".png"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FILE_NOT_FOUND));
    }

    @Test
    void loadAvatar_invalidFilename_isNotFound() {
        assertThatThrownBy(() -> fileStorage.loadAvatar("../secret.png"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FILE_NOT_FOUND));
        assertThatThrownBy(() -> fileStorage.loadAvatar(REF + ".txt"))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FILE_NOT_FOUND));
    }

    @Test
    void requestDeleteAvatar_platformUrlRegistersOpaqueReferenceOnly() {
        String avatarUrl = "/api/files/avatars/" + REF + ".webp";

        fileStorage.requestDeleteAvatar(avatarUrl);
        fileStorage.requestDeleteAvatar("https://example.com/avatar.png");

        verify(resourceStore).requestDelete(eq(new ResourceRef(REF)), eq(CleanupReason.USER_AVATAR));
    }
}

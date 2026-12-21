package com.dayixia.user.impl.storage;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.fileresource.api.ResourceStore;
import com.dayixia.fileresource.api.enums.CleanupReason;
import com.dayixia.fileresource.api.model.ResourceLocation;
import com.dayixia.fileresource.api.model.ResourceMetadata;
import com.dayixia.user.api.model.AvatarContent;
import com.dayixia.user.config.UserFileProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ResourceFileStorageTest {

    private static final long RESOURCE_ID = 42L;
    private static final byte[] PNG_CONTENT = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2};
    private ResourceStore resourceStore;
    private ResourceFileStorage fileStorage;
    private byte[] stored;

    @BeforeEach
    void setUp() {
        resourceStore = mock(ResourceStore.class);
        fileStorage = new ResourceFileStorage(resourceStore, new UserFileProperties("user"));
        when(resourceStore.save(any(ResourceLocation.class), any(InputStream.class),
                any(ResourceMetadata.class))).thenAnswer(invocation -> {
            InputStream input = invocation.getArgument(1);
            stored = input.readAllBytes();
            return RESOURCE_ID;
        });
        when(resourceStore.metadata(RESOURCE_ID, new ResourceLocation("user/avatar")))
                .thenReturn(new ResourceMetadata("image/png", 11L));
        when(resourceStore.openRead(RESOURCE_ID)).thenAnswer(invocation -> new ByteArrayInputStream(stored));
    }

    @Test
    void storeAvatar_returnsResourceIdAndUsesConfiguredLocation() {
        Long resourceId = fileStorage.storeAvatar("avatar.png", PNG_CONTENT);

        assertThat(resourceId).isEqualTo(RESOURCE_ID);
        assertThat(stored).containsExactly(PNG_CONTENT);
        verify(resourceStore).save(eq(new ResourceLocation("user/avatar")),
                any(InputStream.class),
                eq(new ResourceMetadata("image/png", (long) PNG_CONTENT.length)));
    }

    @Test
    void storeAvatar_unsupportedSuffix_rejectedWithoutSaving() {
        assertThatThrownBy(() -> fileStorage.storeAvatar("avatar.gif", new byte[]{1}))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FILE_TYPE_NOT_SUPPORTED));
    }

    @Test
    void storeAvatar_spoofedSuffix_rejected() {
        assertThatThrownBy(() -> fileStorage.storeAvatar("avatar.png",
                "not-an-image".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FILE_TYPE_NOT_SUPPORTED));
        verify(resourceStore, never()).save(any(ResourceLocation.class), any(InputStream.class),
                any(ResourceMetadata.class));
    }

    @Test
    void storeAvatar_mismatchedSuffixAndMagic_rejected() {
        assertThatThrownBy(() -> fileStorage.storeAvatar("avatar.jpg", PNG_CONTENT))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FILE_TYPE_NOT_SUPPORTED));
        verify(resourceStore, never()).save(any(ResourceLocation.class), any(InputStream.class),
                any(ResourceMetadata.class));
    }

    @Test
    void isAvatarOwnedBy_delegatesToResourceStore() {
        when(resourceStore.isOwnedBy(RESOURCE_ID, 7L, new ResourceLocation("user/avatar"))).thenReturn(true);

        assertThat(fileStorage.isAvatarOwnedBy(RESOURCE_ID, 7L)).isTrue();
        assertThat(fileStorage.isAvatarOwnedBy(RESOURCE_ID, 8L)).isFalse();
    }

    @Test
    void loadAvatar_returnsStoredContentAndMetadata() {
        stored = "image-bytes".getBytes(StandardCharsets.UTF_8);

        AvatarContent avatar = fileStorage.loadAvatar(RESOURCE_ID);

        assertThat(avatar.content()).containsExactly(stored);
        assertThat(avatar.contentType()).isEqualTo("image/png");
    }

    @Test
    void loadAvatar_missingResource_throwsFileNotFound() {
        doThrow(new BusinessException(ErrorCode.FILE_NOT_FOUND)).when(resourceStore)
                .metadata(RESOURCE_ID, new ResourceLocation("user/avatar"));

        assertThatThrownBy(() -> fileStorage.loadAvatar(RESOURCE_ID))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FILE_NOT_FOUND));
    }

    @Test
    void requestDeleteAvatar_positiveIdRegistersAsynchronousCleanup() {
        fileStorage.requestDeleteAvatar(RESOURCE_ID);
        fileStorage.requestDeleteAvatar(0L);

        verify(resourceStore).delete(RESOURCE_ID, CleanupReason.USER_AVATAR);
        verify(resourceStore, never()).delete(eq(0L), any());
    }
}

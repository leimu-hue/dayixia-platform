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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ResourceFileStorageTest {

    private static final long RESOURCE_ID = 42L;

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
        byte[] content = "image-bytes".getBytes(java.nio.charset.StandardCharsets.UTF_8);

        Long resourceId = fileStorage.storeAvatar("avatar.png", content);

        assertThat(resourceId).isEqualTo(RESOURCE_ID);
        assertThat(stored).containsExactly(content);
        verify(resourceStore).save(org.mockito.ArgumentMatchers.eq(new ResourceLocation("user/avatar")),
                any(InputStream.class),
                org.mockito.ArgumentMatchers.eq(new ResourceMetadata("image/png", (long) content.length)));
    }

    @Test
    void storeAvatar_unsupportedSuffix_rejectedWithoutSaving() {
        assertThatThrownBy(() -> fileStorage.storeAvatar("avatar.gif", new byte[]{1}))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FILE_TYPE_NOT_SUPPORTED));
    }

    @Test
    void loadAvatar_returnsStoredContentAndMetadata() {
        stored = "image-bytes".getBytes(java.nio.charset.StandardCharsets.UTF_8);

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
    }
}

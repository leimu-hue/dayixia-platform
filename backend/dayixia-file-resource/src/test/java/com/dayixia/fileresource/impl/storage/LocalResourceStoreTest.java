package com.dayixia.fileresource.impl.storage;

import com.dayixia.fileresource.api.enums.CleanupReason;
import com.dayixia.fileresource.api.model.ResourceMetadata;
import com.dayixia.fileresource.api.model.ResourceRef;
import com.dayixia.fileresource.config.FileResourceProperties;
import com.dayixia.fileresource.entity.FileResourceCleanup;
import com.dayixia.fileresource.mapper.FileResourceCleanupMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class LocalResourceStoreTest {

    @TempDir
    Path tempDir;

    @Mock
    private FileResourceCleanupMapper cleanupMapper;

    @Test
    void save_thenOpenRead_preservesBytesAndReturnsOpaqueReference() throws Exception {
        LocalResourceStore store = store();
        byte[] expected = {0, 1, 2, (byte) 255};

        ResourceRef ref = store.save(new ByteArrayInputStream(expected),
                new ResourceMetadata("application/octet-stream", (long) expected.length));

        assertThat(ref.value()).matches("[A-Za-z0-9_-]{22,64}");
        try (var input = store.openRead(ref)) {
            assertThat(input.readAllBytes()).containsExactly(expected);
        }
        try (var files = Files.list(tempDir)) {
            assertThat(files.count()).isEqualTo(1);
        }
    }

    @Test
    void save_lengthMismatch_doesNotLeavePartialResource() throws Exception {
        LocalResourceStore store = store();

        assertThatThrownBy(() -> store.save(new ByteArrayInputStream(new byte[]{1, 2}),
                new ResourceMetadata("", 3L))).isInstanceOf(RuntimeException.class);

        try (var files = Files.list(tempDir)) {
            assertThat(files.count()).isZero();
        }
    }

    @Test
    void requestDelete_validReference_insertsCleanupTask() {
        LocalResourceStore store = store();
        ResourceRef ref = new ResourceRef("a".repeat(32));

        store.requestDelete(ref, CleanupReason.OTHER);

        verify(cleanupMapper).insert(any(FileResourceCleanup.class));
    }

    @Test
    void openRead_invalidReference_isRejectedBeforeFilesystemAccess() {
        LocalResourceStore store = store();

        assertThatThrownBy(() -> store.openRead(new ResourceRef("a".repeat(32) + "../outside")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private LocalResourceStore store() {
        var local = new FileResourceProperties.Local(tempDir.toString());
        var cleanup = new FileResourceProperties.Cleanup(true, 10, null, null);
        return new LocalResourceStore(new FileResourceProperties("LOCAL", local, cleanup), cleanupMapper);
    }
}

package com.dayixia.ai.skill.storage;

import com.dayixia.ai.skill.config.SkillStorageProperties;
import com.dayixia.ai.skill.domain.StoredPackage;
import com.dayixia.ai.skill.support.SkillDigest;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.fileresource.api.ResourceStore;
import com.dayixia.fileresource.api.enums.CleanupReason;
import com.dayixia.fileresource.api.model.ResourceDraft;
import com.dayixia.fileresource.api.model.ResourceLocation;
import com.dayixia.fileresource.api.model.ResourceMetadata;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ResourceSkillStorageTest {

    private static final long RESOURCE_ID = 101L;

    private ResourceStore resourceStore;
    private ResourceSkillStorage storage;
    private ByteArrayOutputStream archivedContent;
    private ResourceDraft draft;

    private static byte[] archive(Map<String, String> files) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer, StandardCharsets.UTF_8)) {
            for (Map.Entry<String, String> file : files.entrySet()) {
                zip.putNextEntry(new ZipEntry(file.getKey()));
                zip.write(file.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return buffer.toByteArray();
    }

    @BeforeEach
    void setUp() {
        resourceStore = mock(ResourceStore.class);
        storage = new ResourceSkillStorage(resourceStore, new SkillStorageProperties("skill"));
        archivedContent = new ByteArrayOutputStream();
        draft = new ResourceDraft() {
            @Override
            public Long resourceId() {
                return RESOURCE_ID;
            }

            @Override
            public OutputStream content() {
                return archivedContent;
            }

            @Override
            public ResourceMetadata metadata() {
                return new ResourceMetadata("application/zip", null);
            }
        };
        when(resourceStore.begin(any(ResourceLocation.class), any(ResourceMetadata.class))).thenReturn(draft);
        when(resourceStore.commit(draft)).thenReturn(RESOURCE_ID);
    }

    @Test
    void store_writesFilesToOneResourceArchive() throws Exception {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("SKILL.md", "body");
        files.put("references/guide.md", "guide");

        StoredPackage result = storage.store("sample", 1, files);

        assertThat(result.resourceId()).isEqualTo(RESOURCE_ID);
        assertThat(result.fileCount()).isEqualTo(1);
        assertThat(result.totalSize()).isEqualTo(9);
        Map<String, String> restored = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archivedContent.toByteArray()),
                StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                restored.put(entry.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        assertThat(restored).containsExactlyInAnyOrderEntriesOf(files);
        verify(resourceStore).begin(new ResourceLocation("skill/version"),
                new ResourceMetadata("application/zip", null));
        verify(resourceStore).commit(draft);
    }

    @Test
    void read_returnsIndexedFileFromResourceId() {
        byte[] zipBytes = archive(Map.of("SKILL.md", "body", "references/guide.md", "guide"));
        when(resourceStore.openRead(RESOURCE_ID)).thenReturn(new ByteArrayInputStream(zipBytes));

        assertThat(storage.read(RESOURCE_ID, "references/guide.md"))
                .isEqualTo("guide".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void readVerified_returnsContentWhenSizeAndDigestMatch() {
        byte[] body = "body".getBytes(StandardCharsets.UTF_8);
        byte[] zipBytes = archive(Map.of("SKILL.md", "body"));
        when(resourceStore.openRead(RESOURCE_ID)).thenReturn(new ByteArrayInputStream(zipBytes));

        assertThat(storage.readVerified(RESOURCE_ID, "SKILL.md", body.length, SkillDigest.sha256(body)))
                .isEqualTo(body);
    }

    @Test
    void readVerified_rejectsTamperedContent() {
        byte[] zipBytes = archive(Map.of("SKILL.md", "body"));
        when(resourceStore.openRead(RESOURCE_ID)).thenReturn(new ByteArrayInputStream(zipBytes));

        assertThatThrownBy(() -> storage.readVerified(RESOURCE_ID, "SKILL.md", 4, SkillDigest.sha256("other")))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_STORAGE_ERROR));
    }

    @Test
    void delete_marksResourceForAsynchronousCleanup() {
        storage.delete(RESOURCE_ID);

        verify(resourceStore).delete(RESOURCE_ID, CleanupReason.SKILL_VERSION);
    }
}

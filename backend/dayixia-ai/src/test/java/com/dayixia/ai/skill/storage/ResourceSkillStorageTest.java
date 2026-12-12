package com.dayixia.ai.skill.storage;

import com.dayixia.ai.skill.domain.StoredPackage;
import com.dayixia.fileresource.api.enums.CleanupReason;
import com.dayixia.fileresource.api.model.ResourceMetadata;
import com.dayixia.fileresource.api.model.ResourceRef;
import com.dayixia.fileresource.api.ResourceStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ResourceSkillStorageTest {

    private static final String REF = "0123456789abcdef0123456789abcdef";

    private ResourceStore resourceStore;
    private ResourceSkillStorage storage;
    private byte[] archivedContent;

    @BeforeEach
    void setUp() {
        resourceStore = mock(ResourceStore.class);
        storage = new ResourceSkillStorage(resourceStore);
        when(resourceStore.save(any(InputStream.class), any(ResourceMetadata.class))).thenAnswer(invocation -> {
            try (InputStream input = invocation.getArgument(0)) {
                archivedContent = input.readAllBytes();
            }
            return new ResourceRef(REF);
        });
    }

    @Test
    void store_writesFilesToOneResourceArchive() throws Exception {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("SKILL.md", "body");
        files.put("references/guide.md", "guide");

        StoredPackage result = storage.store("sample", 1, files);

        assertThat(result.resourceRef()).isEqualTo(REF);
        assertThat(result.fileCount()).isEqualTo(1);
        assertThat(result.totalSize()).isEqualTo(9);
        Map<String, String> restored = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archivedContent),
                StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                restored.put(entry.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        assertThat(restored).containsExactlyInAnyOrderEntriesOf(files);
    }

    @Test
    void read_returnsIndexedFileFromOpaqueResource() throws Exception {
        byte[] zipBytes = archive(Map.of("SKILL.md", "body", "references/guide.md", "guide"));
        when(resourceStore.openRead(new ResourceRef(REF))).thenReturn(new ByteArrayInputStream(zipBytes));

        assertThat(storage.read(REF, "references/guide.md")).isEqualTo("guide".getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void delete_registersAsynchronousCleanupInsteadOfDeletingSynchronously() {
        storage.delete(REF);

        verify(resourceStore).requestDelete(new ResourceRef(REF), CleanupReason.SKILL_VERSION);
    }

    private static byte[] archive(Map<String, String> files) throws Exception {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(buffer, StandardCharsets.UTF_8)) {
            for (Map.Entry<String, String> file : files.entrySet()) {
                zip.putNextEntry(new ZipEntry(file.getKey()));
                zip.write(file.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return buffer.toByteArray();
    }
}

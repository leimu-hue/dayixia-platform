package com.dayixia.ai.skill.storage;

import com.dayixia.ai.skill.config.SkillStorageProperties;
import com.dayixia.ai.skill.domain.StoredPackage;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.fileresource.api.ResourceStore;
import com.dayixia.fileresource.api.enums.CleanupReason;
import com.dayixia.fileresource.api.model.ResourceDraft;
import com.dayixia.fileresource.api.model.ResourceMetadata;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * 技能包与统一文件资源服务之间的适配器。
 */
@Component
@RequiredArgsConstructor
public class ResourceSkillStorage {

    private static final long MAX_ARCHIVE_BYTES = 12L * 1024 * 1024;
    private static final int MAX_ENTRY_BYTES = 1024 * 1024;

    private final ResourceStore resourceStore;
    private final SkillStorageProperties properties;

    public StoredPackage store(String skillName, int revision, Map<String, String> files) {
        if (files == null || files.isEmpty() || !files.containsKey("SKILL.md")) {
            throw new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, "SKILL.md");
        }
        ResourceDraft draft = resourceStore.begin(properties.versionLocation(),
                new ResourceMetadata("application/zip", null));
        try {
            try (ZipOutputStream zip = new ZipOutputStream(
                    new LimitedOutputStream(draft.content(), MAX_ARCHIVE_BYTES), StandardCharsets.UTF_8)) {
                for (Map.Entry<String, String> file : files.entrySet()) {
                    zip.putNextEntry(new ZipEntry(file.getKey()));
                    zip.write(file.getValue().getBytes(StandardCharsets.UTF_8));
                    zip.closeEntry();
                }
            }
            Long resourceId = resourceStore.commit(draft);
            int totalSize = files.values().stream()
                    .mapToInt(text -> text.getBytes(StandardCharsets.UTF_8).length).sum();
            return new StoredPackage(resourceId, files.size() - 1, totalSize);
        } catch (IOException e) {
            resourceStore.abort(draft);
            throw new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, e);
        } catch (RuntimeException e) {
            resourceStore.abort(draft);
            throw e;
        }
    }

    public byte[] read(Long resourceId, String relativePath) {
        try (InputStream input = resourceStore.openRead(resourceId);
             ZipInputStream zip = new ZipInputStream(input, StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory() || !relativePath.equals(entry.getName())) {
                    continue;
                }
                byte[] content = zip.readNBytes(MAX_ENTRY_BYTES + 1);
                if (content.length > MAX_ENTRY_BYTES) {
                    throw new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, relativePath);
                }
                return content;
            }
            throw new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, relativePath);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, e, relativePath);
        } catch (BusinessException e) {
            if (e.getErrorCode() == ErrorCode.SKILL_STORAGE_ERROR) {
                throw e;
            }
            throw new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, e, relativePath);
        }
    }

    public void delete(Long resourceId) {
        if (resourceId == null || resourceId <= 0) {
            return;
        }
        resourceStore.delete(resourceId, CleanupReason.SKILL_VERSION);
    }

    private static final class LimitedOutputStream extends FilterOutputStream {

        private final long limit;
        private long written;

        private LimitedOutputStream(OutputStream output, long limit) {
            super(output);
            this.limit = limit;
        }

        @Override
        public void write(int value) throws IOException {
            requireCapacity(1);
            out.write(value);
            written++;
        }

        @Override
        public void write(byte[] bytes, int offset, int length) throws IOException {
            requireCapacity(length);
            out.write(bytes, offset, length);
            written += length;
        }

        private void requireCapacity(int length) {
            if (written + length > limit) {
                throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
            }
        }
    }
}

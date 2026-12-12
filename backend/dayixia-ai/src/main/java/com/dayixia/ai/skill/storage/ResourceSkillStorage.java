package com.dayixia.ai.skill.storage;

import com.dayixia.ai.skill.domain.StoredPackage;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.fileresource.api.enums.CleanupReason;
import com.dayixia.fileresource.api.model.ResourceMetadata;
import com.dayixia.fileresource.api.model.ResourceRef;
import com.dayixia.fileresource.api.ResourceStore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * 技能文件与通用资源模块之间的适配器。数据库只保存 ResourceRef。
 */
@Component
@RequiredArgsConstructor
public class ResourceSkillStorage {

    private static final int MAX_ARCHIVE_BYTES = 12 * 1024 * 1024;
    private static final int MAX_ENTRY_BYTES = 1024 * 1024;

    private final ResourceStore resourceStore;

    public StoredPackage store(String skillName, int revision, Map<String, String> files) {
        if (files == null || files.isEmpty() || !files.containsKey("SKILL.md")) {
            throw new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, "SKILL.md");
        }
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(buffer, StandardCharsets.UTF_8)) {
                for (Map.Entry<String, String> file : files.entrySet()) {
                    zip.putNextEntry(new ZipEntry(file.getKey()));
                    zip.write(file.getValue().getBytes(StandardCharsets.UTF_8));
                    zip.closeEntry();
                }
            }
            byte[] archive = buffer.toByteArray();
            if (archive.length > MAX_ARCHIVE_BYTES) {
                throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
            }
            ResourceRef ref = resourceStore.save(new ByteArrayInputStream(archive),
                    new ResourceMetadata("application/zip", (long) archive.length));
            int totalSize = files.values().stream()
                    .mapToInt(text -> text.getBytes(StandardCharsets.UTF_8).length).sum();
            return new StoredPackage(ref.value(), files.size() - 1, totalSize);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, e);
        }
    }

    public byte[] read(String resourceRef, String relativePath) {
        ResourceRef ref;
        try {
            ref = ResourceRef.fromString(resourceRef);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, e, relativePath);
        }
        try (InputStream input = resourceStore.openRead(ref);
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

    public void delete(String resourceRef) {
        try {
            resourceStore.requestDelete(ResourceRef.fromString(resourceRef), CleanupReason.SKILL_VERSION);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, e, "resourceRef");
        }
    }
}

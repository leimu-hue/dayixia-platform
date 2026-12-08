package com.dayixia.ai.skill.storage;

import com.dayixia.ai.skill.config.SkillStorageProperties;
import com.dayixia.ai.skill.domain.StoredPackage;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 本地技能文件存储测试（对应测试计划 2.8）。
 */
class LocalSkillStorageTest {

    @TempDir
    Path root;

    private static Map<String, byte[]> files() {
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("SKILL.md", bytes("body"));
        files.put("references/a.md", bytes("detail"));
        return files;
    }

    private static byte[] bytes(String value) {
        return value.getBytes(UTF_8);
    }

    @Test
    void storeThenReadRoundTripsEntryAndResource() {
        LocalSkillStorage storage = new LocalSkillStorage(new SkillStorageProperties(root.toString()));

        StoredPackage stored = storage.store("admin-page-builder", 1, files());

        assertThat(stored.storageKey()).startsWith("admin-page-builder/1-");
        assertThat(stored.fileCount()).isEqualTo(1);
        assertThat(stored.totalSize()).isEqualTo(4 + 6);
        assertThat(new String(storage.read(stored.storageKey(), "SKILL.md"), UTF_8)).isEqualTo("body");
        assertThat(new String(storage.read(stored.storageKey(), "references/a.md"), UTF_8)).isEqualTo("detail");
        assertThat(root.resolve(stored.storageKey()).resolve("SKILL.md")).exists();
    }

    @Test
    void deleteRemovesDirectoryAndIsIdempotent() {
        LocalSkillStorage storage = new LocalSkillStorage(new SkillStorageProperties(root.toString()));
        StoredPackage stored = storage.store("admin-page-builder", 1, files());

        storage.delete(stored.storageKey());
        storage.delete(stored.storageKey());

        assertThat(root.resolve(stored.storageKey())).doesNotExist();
    }

    @Test
    void read_rejectsPathTraversal() {
        LocalSkillStorage storage = new LocalSkillStorage(new SkillStorageProperties(root.toString()));
        StoredPackage stored = storage.store("admin-page-builder", 1, files());

        assertThatThrownBy(() -> storage.read(stored.storageKey(), "../secret.md"))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_STORAGE_ERROR));
    }

    @Test
    void store_requiresEntryFile() {
        LocalSkillStorage storage = new LocalSkillStorage(new SkillStorageProperties(root.toString()));

        assertThatThrownBy(() -> storage.store("admin-page-builder", 1, Map.of("references/a.md", bytes("x"))))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_STORAGE_ERROR));
    }

    @Test
    void read_missingFileIsStorageError() {
        LocalSkillStorage storage = new LocalSkillStorage(new SkillStorageProperties(root.toString()));
        StoredPackage stored = storage.store("admin-page-builder", 1, files());

        assertThatThrownBy(() -> storage.read(stored.storageKey(), "missing.md"))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_STORAGE_ERROR));
    }

    @Test
    void store_keepsStagingDirectoryClean() throws IOException {
        LocalSkillStorage storage = new LocalSkillStorage(new SkillStorageProperties(root.toString()));

        storage.store("admin-page-builder", 1, files());

        Path staging = root.resolve(".staging");
        assertThat(Files.exists(staging) ? Files.list(staging).count() : 0).isZero();
    }
}

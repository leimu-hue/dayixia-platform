package com.dayixia.ai.support.archive.service;

import com.dayixia.ai.support.archive.enums.Kind;
import com.dayixia.ai.support.archive.exception.ArchiveException;
import com.dayixia.ai.support.archive.model.ArchiveExtractSummary;
import com.dayixia.ai.support.archive.model.ArchiveLimits;
import com.dayixia.ai.support.archive.util.ArchivePaths;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 ZIP 安全解压及异常清理行为。
 */
class SafeZipExtractorTest {

    @TempDir
    Path tempDir;

    private final SafeZipExtractor extractor = new SafeZipExtractor();
    private final ArchiveLimits limits = new ArchiveLimits(1024 * 1024, 1024 * 1024, 10, 1024,
            Duration.ofSeconds(1), Duration.ofSeconds(1), Duration.ofSeconds(2), 2,
            List.of("github.com"), true, "test-agent");

    @Test
    void extract_stripsUniqueRootAndCountsActualBytes() throws IOException {
        Path zip = archive("valid.zip", "repo-main/docs/readme.md", "safe");
        Path output = tempDir.resolve("out");

        ArchiveExtractSummary summary = extractor.extract(zip, output, limits);

        assertThat(summary.fileCount()).isEqualTo(1);
        assertThat(summary.totalBytes()).isEqualTo(4);
        assertThat(summary.strippedPrefix()).isEqualTo("repo-main/");
        assertThat(Files.readString(output.resolve("docs/readme.md"))).isEqualTo("safe");
    }

    @Test
    void extract_rejectsPathTraversalAndLeavesNoFiles() throws IOException {
        Path zip = archive("traversal.zip", "../escape.txt", "unsafe");
        Path output = tempDir.resolve("out");

        assertThatThrownBy(() -> extractor.extract(zip, output, limits))
                .isInstanceOf(ArchiveException.class)
                .extracting(e -> ((ArchiveException) e).kind())
                .isEqualTo(Kind.INVALID);

        assertThat(Files.exists(output)).isFalse();
        assertThat(Files.exists(tempDir.resolve("escape.txt"))).isFalse();
    }

    @Test
    void extract_rejectsCaseInsensitiveDuplicateEntries() throws IOException {
        Path zip = tempDir.resolve("duplicate.zip");
        try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(zip))) {
            add(output, "docs/a.md", "one");
            add(output, "docs/A.md", "two");
        }

        assertThatThrownBy(() -> extractor.extract(zip, tempDir.resolve("out"), limits))
                .isInstanceOf(ArchiveException.class)
                .extracting(e -> ((ArchiveException) e).kind())
                .isEqualTo(Kind.INVALID);
    }

    @Test
    void extract_rejectsArchivesWithTooManyEntries() throws IOException {
        Path zip = tempDir.resolve("too-many-entries.zip");
        try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(zip))) {
            for (int i = 0; i <= SafeZipExtractor.MAX_ARCHIVE_ENTRIES; i++) {
                add(output, "directory-" + i + "/entry.txt", "");
            }
        }

        assertThatThrownBy(() -> extractor.extract(zip, tempDir.resolve("out"), limits))
                .isInstanceOf(ArchiveException.class)
                .extracting(e -> ((ArchiveException) e).kind())
                .isEqualTo(Kind.TOO_LARGE);
        assertThat(Files.exists(tempDir.resolve("out"))).isFalse();
    }

    @Test
    void archivePaths_rejectsDriveAndBackslash() {
        assertThatThrownBy(() -> ArchivePaths.requireSafeEntryPath("C:/tmp/file.txt", 255))
                .isInstanceOf(ArchiveException.class);
        assertThatThrownBy(() -> ArchivePaths.requireSafeEntryPath("docs\\file.txt", 255))
                .isInstanceOf(ArchiveException.class);
    }

    private Path archive(String name, String entryName, String content) throws IOException {
        Path zip = tempDir.resolve(name);
        try (ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(zip))) {
            add(output, entryName, content);
        }
        return zip;
    }

    private static void add(ZipOutputStream output, String name, String content) throws IOException {
        output.putNextEntry(new ZipEntry(name));
        output.write(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        output.closeEntry();
    }
}

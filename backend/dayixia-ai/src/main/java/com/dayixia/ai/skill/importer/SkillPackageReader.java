package com.dayixia.ai.skill.importer;

import com.dayixia.ai.skill.api.model.SkillImportWarningVO;
import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.ai.skill.domain.SkillDocument;
import com.dayixia.ai.skill.domain.SkillFileContent;
import com.dayixia.ai.skill.domain.SkillPackage;
import com.dayixia.ai.skill.importer.model.SkillArchiveEntry;
import com.dayixia.ai.skill.importer.model.SkillArchiveScan;
import com.dayixia.ai.skill.importer.model.SkillArchiveStripped;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.fileresource.api.model.ResourceRef;
import com.dayixia.fileresource.api.ResourceStore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.io.PushbackInputStream;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 技能包读取：从已保存的原始包资源中按候选根解析说明文件与白名单文本资源。
 *
 * <p>仅通过 ResourceStore 流式读取，不暴露暂存路径；路径穿越、条目数、单文件与解压总量、
 * 扩展名白名单、大小写冲突均在解析时校验。
 */
@Component
@RequiredArgsConstructor
public class SkillPackageReader {

    /**
     * 入口文件名。
     */
    public static final String ENTRY_FILE = SkillArchive.ENTRY_FILE;
    /**
     * 解压总量超过上限的说明。
     */
    private static final String SKIPPED_FILE = "SKIPPED_FILE";
    /**
     * 忽略的系统生成文件计数。
     */
    private static final String IGNORED_SYSTEM_FILE = "IGNORED_SYSTEM_FILE";
    /**
     * 目录名与名称不一致。
     */
    private static final String NAME_DIR_MISMATCH = "NAME_DIR_MISMATCH";

    private final SkillImportProperties properties;
    private final SkillFrontmatterParser frontmatterParser;
    private final ResourceStore resourceStore;

    private static void requireCaseUnique(List<SkillFileContent> resources) {
        Map<String, String> seen = new LinkedHashMap<>();
        seen.put(ENTRY_FILE.toLowerCase(Locale.ROOT), ENTRY_FILE);
        for (SkillFileContent resource : resources) {
            String key = resource.path().toLowerCase(Locale.ROOT);
            String existing = seen.putIfAbsent(key, resource.path());
            if (existing != null) {
                throw invalid("path case conflict: " + resource.path());
            }
        }
    }

    private static SkillImportWarningVO warning(String code, String path, String message) {
        return new SkillImportWarningVO(code, path, message);
    }

    private static BusinessException invalid(String detail) {
        return new BusinessException(ErrorCode.SKILL_PACKAGE_INVALID, detail);
    }

    /**
     * Reads a candidate directly from the persisted resource stream; no local archive path is exposed.
     */
    public SkillPackage read(ResourceRef packageRef, String root) {
        String requestedRoot = SkillPaths.normalizeRelative(root);
        SkillArchiveScan scan;
        try (InputStream input = resourceStore.openRead(packageRef);
             PushbackInputStream source = new PushbackInputStream(input, 4)) {
            if (!SkillArchive.isZip(source)) {
                if (!requestedRoot.isEmpty()) {
                    throw new BusinessException(ErrorCode.SKILL_PACKAGE_AMBIGUOUS);
                }
                return readMarkdown(source);
            }
            scan = SkillArchive.read(source, properties);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SKILL_PACKAGE_INVALID, e, "package");
        }
        return readZip(packageRef, requestedRoot, scan);
    }

    private SkillPackage readZip(ResourceRef packageRef, String root, SkillArchiveScan scan) {
        SkillArchiveStripped stripped = SkillArchive.stripWrapper(scan.entries());
        List<SkillArchiveEntry> scoped = SkillArchive.under(stripped.entries(), root);
        SkillArchiveEntry anchor = scoped.stream()
                .filter(entry -> entry.path().equalsIgnoreCase(ENTRY_FILE))
                .findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.SKILL_PACKAGE_AMBIGUOUS));
        Map<String, String> contents = readSelectedEntries(packageRef, scan, scoped);
        String entryText = contents.get(anchor.entryName());
        if (entryText == null) {
            throw invalid("missing " + ENTRY_FILE);
        }
        SkillDocument document = frontmatterParser.parse(entryText);
        List<SkillImportWarningVO> warnings = new ArrayList<>();
        addScanWarnings(scan, warnings);
        List<SkillFileContent> resources = new ArrayList<>();
        for (SkillArchiveEntry entry : scoped.stream()
                .filter(item -> !item.path().equalsIgnoreCase(ENTRY_FILE))
                .sorted(Comparator.comparing(SkillArchiveEntry::path))
                .toList()) {
            validateResourceDepth(entry.path());
            String content = contents.get(entry.entryName());
            if (content == null) {
                throw invalid("missing entry: " + entry.path());
            }
            resources.add(SkillFileContent.of(entry.path(), content));
        }
        if (resources.size() > properties.maxFiles()) {
            throw invalid("files");
        }
        requireCaseUnique(resources);
        String directoryName = root.isEmpty() ? "" : SkillPaths.fileNameOf(root);
        if (!directoryName.isEmpty() && !directoryName.equals(document.frontmatter().name())) {
            warnings.add(warning(NAME_DIR_MISMATCH, root, "directory name differs from frontmatter name"));
        }
        return new SkillPackage(document.frontmatter(), document.content(), List.copyOf(resources),
                List.copyOf(warnings));
    }

    private Map<String, String> readSelectedEntries(ResourceRef packageRef, SkillArchiveScan scan,
                                                     List<SkillArchiveEntry> scoped) {
        Map<String, SkillArchiveEntry> selected = new HashMap<>();
        for (SkillArchiveEntry entry : scoped) {
            selected.put(entry.entryName(), entry);
        }
        Map<String, String> contents = new HashMap<>();
        Set<String> normalizedPaths = new HashSet<>();
        long totalSize = 0;
        int fileEntries = 0;
        byte[] buffer = new byte[8192];
        try (InputStream input = resourceStore.openRead(packageRef);
             ZipInputStream zip = new ZipInputStream(input, StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    zip.closeEntry();
                    continue;
                }
                if (++fileEntries > SkillArchive.MAX_ARCHIVE_ENTRIES) {
                    throw invalid("entries");
                }
                String safePath = SkillArchive.entryPath(entry.getName());
                if (!normalizedPaths.add(safePath.toLowerCase(Locale.ROOT))) {
                    throw invalid("duplicate path: " + safePath);
                }
                SkillArchiveEntry selectedEntry = selected.get(entry.getName());
                long fileLimit = selectedEntry == null ? Long.MAX_VALUE
                        : SkillArchive.isAnchor(selectedEntry.path())
                        ? properties.maxContentSize().toBytes() : properties.maxFileSize().toBytes();
                ByteArrayOutputStream selectedBytes = selectedEntry == null ? null : new ByteArrayOutputStream();
                long entrySize = 0;
                int read;
                while ((read = zip.read(buffer)) != -1) {
                    if (read == 0) {
                        continue;
                    }
                    entrySize += read;
                    totalSize += read;
                    if (totalSize > properties.maxExtractedSize().toBytes()) {
                        throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
                    }
                    if (entrySize > fileLimit) {
                        throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
                    }
                    if (selectedBytes != null) {
                        selectedBytes.write(buffer, 0, read);
                    }
                }
                zip.closeEntry();
                if (selectedEntry != null) {
                    contents.put(entry.getName(), decodeText(selectedBytes.toByteArray(), selectedEntry.path()));
                }
            }
            return contents;
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SKILL_PACKAGE_INVALID, e, "package");
        }
    }

    private SkillPackage readMarkdown(InputStream input) throws IOException {
        byte[] raw = input.readNBytes((int) properties.maxPackageSize().toBytes() + 1);
        if (raw.length > properties.maxPackageSize().toBytes()) {
            throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
        }
        String text = decodeText(raw, "content");
        SkillDocument document = frontmatterParser.parse(text);
        return new SkillPackage(document.frontmatter(), document.content(), List.of(), List.of());
    }

    private String decodeText(byte[] raw, String path) {
        String text;
        try {
            text = SkillArchive.decodeStrict(raw);
        } catch (CharacterCodingException e) {
            throw new BusinessException(ErrorCode.SKILL_PACKAGE_INVALID, e, "content: " + path);
        }
        if (text.indexOf('\0') >= 0) {
            throw invalid("content: " + path);
        }
        return text;
    }

    private void addScanWarnings(SkillArchiveScan scan, List<SkillImportWarningVO> warnings) {
        if (scan.ignoredFiles() > 0) {
            warnings.add(warning(IGNORED_SYSTEM_FILE, "", scan.ignoredFiles() + " system files ignored"));
        }
        if (scan.skippedFiles() > 0) {
            warnings.add(warning(SKIPPED_FILE, "", scan.skippedFiles() + " unsupported files skipped"));
        }
    }

    private void validateResourceDepth(String path) {
        if (path.split("/", -1).length > properties.maxPathDepth()) {
            throw invalid("path depth: " + path);
        }
    }

}

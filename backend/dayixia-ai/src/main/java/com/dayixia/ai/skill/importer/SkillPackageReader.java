package com.dayixia.ai.skill.importer;

import com.dayixia.ai.skill.api.model.SkillImportCandidateVO;
import com.dayixia.ai.skill.api.model.SkillImportWarningVO;
import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.ai.skill.domain.SkillDocument;
import com.dayixia.ai.skill.domain.SkillFileContent;
import com.dayixia.ai.skill.domain.SkillPackage;
import com.dayixia.ai.skill.importer.exception.SkillPathRequiredException;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 技能包读取：ZIP 解包、技能定位、资源收集与校验。
 *
 * <p>全部在内存中解析，不把压缩包解压到磁盘；解析通过后才由写入器落盘。
 * 路径穿越、条目数、单文件与总大小、扩展名白名单、大小写冲突在解析阶段拒绝，
 * 不做部分导入。
 */
@Component
@RequiredArgsConstructor
public class SkillPackageReader {

    /**
     * 入口文件名。
     */
    public static final String ENTRY_FILE = "SKILL.md";
    /**
     * ZIP 本地文件头魔数。
     */
    private static final byte[] ZIP_MAGIC = {0x50, 0x4B, 0x03, 0x04};
    /**
     * 允许的文本资源扩展名。
     */
    private static final Set<String> TEXT_EXTENSIONS = Set.of(
            "md", "markdown", "txt", "json", "yaml", "yml", "csv", "tsv", "xml");
    /**
     * 系统生成文件，直接忽略。
     */
    private static final Set<String> SYSTEM_FILES = Set.of(".DS_Store", "Thumbs.db");
    /**
     * 系统生成目录前缀。
     */
    private static final String SYSTEM_DIR_PREFIX = "__MACOSX/";
    /**
     * 候选技能最多返回数量。
     */
    private static final int MAX_CANDIDATES = 5;
    /**
     * 条目总数相对保留文件数的倍数上限。
     */
    private static final int ENTRY_COUNT_FACTOR = 2;

    private final SkillImportProperties properties;
    private final SkillFrontmatterParser frontmatterParser;

    private static boolean isSystemFile(String path) {
        return path.startsWith(SYSTEM_DIR_PREFIX)
                || path.contains("/" + SYSTEM_DIR_PREFIX)
                || SYSTEM_FILES.contains(SkillPaths.fileNameOf(path));
    }

    private static boolean hasTextExtension(String path) {
        return TEXT_EXTENSIONS.contains(extensionOf(path));
    }

    private static String extensionOf(String path) {
        String name = SkillPaths.fileNameOf(path);
        int index = name.lastIndexOf('.');
        return index < 0 ? "" : name.substring(index + 1).toLowerCase(Locale.ROOT);
    }

    private static String baseNameOf(String filename) {
        if (filename == null) {
            return "";
        }
        String name = SkillPaths.fileNameOf(filename.trim());
        int index = name.lastIndexOf('.');
        return index <= 0 ? name : name.substring(0, index);
    }

    private static void requireCaseUnique(List<SkillFileContent> resources) {
        Map<String, String> seen = new LinkedHashMap<>();
        seen.put(ENTRY_FILE.toLowerCase(Locale.ROOT), ENTRY_FILE);
        for (SkillFileContent resource : resources) {
            String key = resource.path().toLowerCase(Locale.ROOT);
            String existing = seen.putIfAbsent(key, resource.path());
            if (existing != null) {
                throw new BusinessException(ErrorCode.SKILL_PACKAGE_INVALID, "path case conflict: " + resource.path());
            }
        }
    }

    private static boolean isZip(byte[] bytes) {
        if (bytes.length < ZIP_MAGIC.length) {
            return false;
        }
        for (int index = 0; index < ZIP_MAGIC.length; index++) {
            if (bytes[index] != ZIP_MAGIC[index]) {
                return false;
            }
        }
        return true;
    }

    private static String decodeStrict(byte[] bytes) throws CharacterCodingException {
        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        String text = decoder.decode(ByteBuffer.wrap(bytes)).toString();
        return !text.isEmpty() && text.charAt(0) == '\uFEFF' ? text.substring(1) : text;
    }

    private static SkillImportWarningVO warning(String code, String path, String message) {
        return new SkillImportWarningVO(code, path, message);
    }

    private static BusinessException invalid(String detail) {
        return new BusinessException(ErrorCode.SKILL_PACKAGE_INVALID, detail);
    }

    /**
     * 读取技能包。
     *
     * @param bytes         包字节（ZIP 或 Markdown）
     * @param filename      文件名，用于单文件技能的名称校验
     * @param requestedPath 包内技能子路径，可为空
     * @return 解析后的技能包
     * @throws BusinessException          包不合法、超限或指定 path 无法定位唯一技能
     * @throws SkillPathRequiredException 包内存在多个技能且未指定 path
     */
    public SkillPackage read(byte[] bytes, String filename, String requestedPath) {
        if (bytes == null || bytes.length == 0) {
            throw invalid("package");
        }
        if (bytes.length > properties.maxPackageSize().toBytes()) {
            throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
        }
        String path = SkillPaths.normalizeRelative(requestedPath);
        if (isZip(bytes)) {
            return readZip(bytes, path);
        }
        return readMarkdown(bytes, filename);
    }

    private SkillPackage readMarkdown(byte[] bytes, String filename) {
        String text;
        try {
            text = decodeStrict(bytes);
        } catch (CharacterCodingException e) {
            throw new BusinessException(ErrorCode.SKILL_PACKAGE_INVALID, e, "content");
        }
        if (text.indexOf('\0') >= 0) {
            throw invalid("content");
        }
        SkillDocument document = frontmatterParser.parse(text);
        // 约定入口名（SKILL.md）不参与名称一致性校验，其余文件名去扩展名后必须与 name 相同；
        // 这里比的是完整文件名，用去扩展名的 baseName 永远不可能等于 SKILL.md
        String fileName = SkillPaths.fileNameOf(filename);
        String baseName = baseNameOf(fileName);
        if (!fileName.isEmpty() && !ENTRY_FILE.equalsIgnoreCase(fileName)
                && !baseName.equals(document.frontmatter().name())) {
            throw invalid("name");
        }
        return new SkillPackage(document.frontmatter(), document.content(), List.of(), List.of());
    }

    private SkillPackage readZip(byte[] bytes, String requestedPath) {
        Map<String, byte[]> retained = new LinkedHashMap<>();
        List<SkillImportWarningVO> warnings = new ArrayList<>();
        long totalSize = 0;
        int entryCount = 0;
        int ignoredCount = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                entryCount++;
                if (entryCount > properties.maxFiles() * ENTRY_COUNT_FACTOR) {
                    throw invalid("entries");
                }
                String path = validateEntryPath(entry.getName());
                if (entry.isDirectory()) {
                    continue;
                }
                if (isSystemFile(path)) {
                    ignoredCount++;
                    continue;
                }
                if (!hasTextExtension(path)) {
                    warnings.add(warning("SKIPPED_FILE", path, "unsupported file type"));
                    continue;
                }
                byte[] raw = readEntry(zip, path);
                totalSize += raw.length;
                if (totalSize > properties.maxExtractedSize().toBytes()) {
                    throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
                }
                String text;
                try {
                    text = decodeStrict(raw);
                } catch (CharacterCodingException e) {
                    if (ENTRY_FILE.equalsIgnoreCase(SkillPaths.fileNameOf(path))) {
                        throw new BusinessException(ErrorCode.SKILL_PACKAGE_INVALID, e, "content: " + path);
                    }
                    warnings.add(warning("SKIPPED_FILE", path, "not valid UTF-8 text"));
                    continue;
                }
                if (text.indexOf('\0') >= 0) {
                    if (ENTRY_FILE.equalsIgnoreCase(SkillPaths.fileNameOf(path))) {
                        throw invalid("content: " + path);
                    }
                    warnings.add(warning("SKIPPED_FILE", path, "binary content"));
                    continue;
                }
                retained.put(path, text.getBytes(StandardCharsets.UTF_8));
            }
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SKILL_PACKAGE_INVALID, e, "package");
        }
        if (ignoredCount > 0) {
            warnings.add(warning("IGNORED_SYSTEM_FILE", "", ignoredCount + " system files ignored"));
        }
        Map<String, byte[]> files = stripWrapperDirectory(retained);
        return locate(files, requestedPath, warnings);
    }

    private SkillPackage locate(Map<String, byte[]> files, String requestedPath, List<SkillImportWarningVO> warnings) {
        if (!requestedPath.isEmpty()) {
            return locateRequested(files, requestedPath, warnings);
        }
        List<String> entries = files.keySet().stream()
                .filter(path -> ENTRY_FILE.equalsIgnoreCase(SkillPaths.fileNameOf(path)))
                .toList();
        if (entries.size() == 1) {
            return directoryPackage(files, SkillPaths.parentOf(entries.get(0)), warnings);
        }
        if (entries.size() > 1) {
            throw new SkillPathRequiredException(candidatesOf(files, entries), warnings);
        }
        List<String> markdownFiles = files.keySet().stream()
                .filter(path -> "md".equalsIgnoreCase(extensionOf(path)))
                .toList();
        if (markdownFiles.size() == 1) {
            return singleFilePackage(files, markdownFiles.get(0));
        }
        throw invalid("package");
    }

    private SkillPackage locateRequested(Map<String, byte[]> files, String requestedPath,
                                         List<SkillImportWarningVO> warnings) {
        if ("md".equalsIgnoreCase(extensionOf(requestedPath))) {
            if (!files.containsKey(requestedPath)) {
                throw new BusinessException(ErrorCode.SKILL_PACKAGE_AMBIGUOUS);
            }
            return singleFilePackage(files, requestedPath);
        }
        String entryKey = SkillPaths.resolve(requestedPath, ENTRY_FILE);
        if (!files.containsKey(entryKey)) {
            throw new BusinessException(ErrorCode.SKILL_PACKAGE_AMBIGUOUS);
        }
        return directoryPackage(files, requestedPath, warnings);
    }

    private SkillPackage singleFilePackage(Map<String, byte[]> files, String path) {
        byte[] bytes = files.get(path);
        SkillDocument document = frontmatterParser.parse(new String(bytes, StandardCharsets.UTF_8));
        String fileName = SkillPaths.fileNameOf(path);
        String baseName = baseNameOf(fileName);
        if (!ENTRY_FILE.equalsIgnoreCase(fileName) && !baseName.equals(document.frontmatter().name())) {
            throw invalid("name");
        }
        return new SkillPackage(document.frontmatter(), document.content(), List.of(), List.of());
    }

    private SkillPackage directoryPackage(Map<String, byte[]> files, String root, List<SkillImportWarningVO> warnings) {
        String entryKey = SkillPaths.resolve(root, ENTRY_FILE);
        byte[] entryBytes = files.get(entryKey);
        if (entryBytes == null) {
            throw new BusinessException(ErrorCode.SKILL_PACKAGE_AMBIGUOUS);
        }
        SkillDocument document = frontmatterParser.parse(new String(entryBytes, StandardCharsets.UTF_8));
        String prefix = root.isEmpty() ? "" : root + "/";
        List<SkillFileContent> resources = new ArrayList<>();
        for (Map.Entry<String, byte[]> entry : files.entrySet()) {
            String path = entry.getKey();
            if (path.equals(entryKey)) {
                continue;
            }
            if (!prefix.isEmpty() && !path.startsWith(prefix)) {
                warnings.add(warning("RESOURCE_OUTSIDE_BUNDLE", path, "file is outside the skill directory"));
                continue;
            }
            resources.add(SkillFileContent.of(path.substring(prefix.length()), entry.getValue()));
        }
        if (resources.size() > properties.maxFiles()) {
            throw invalid("files");
        }
        requireCaseUnique(resources);
        String directoryName = root.isEmpty() ? "" : SkillPaths.fileNameOf(root);
        if (!directoryName.isEmpty() && !directoryName.equals(document.frontmatter().name())) {
            warnings.add(warning("NAME_DIR_MISMATCH", root, "directory name differs from frontmatter name"));
        }
        return new SkillPackage(document.frontmatter(), document.content(), List.copyOf(resources),
                List.copyOf(warnings));
    }

    private List<SkillImportCandidateVO> candidatesOf(Map<String, byte[]> files, List<String> entries) {
        List<SkillImportCandidateVO> candidates = new ArrayList<>();
        for (String entry : entries) {
            if (candidates.size() >= MAX_CANDIDATES) {
                break;
            }
            String root = SkillPaths.parentOf(entry);
            candidates.add(new SkillImportCandidateVO(root, candidateName(files.get(entry))));
        }
        return candidates;
    }

    private String candidateName(byte[] entryBytes) {
        try {
            return frontmatterParser.parse(new String(entryBytes, StandardCharsets.UTF_8)).frontmatter().name();
        } catch (BusinessException e) {
            return "";
        }
    }

    private Map<String, byte[]> stripWrapperDirectory(Map<String, byte[]> files) {
        if (files.isEmpty()) {
            return files;
        }
        String prefix = null;
        for (String path : files.keySet()) {
            int index = path.indexOf('/');
            if (index < 0) {
                return files;
            }
            String first = path.substring(0, index);
            if (prefix == null) {
                prefix = first;
            } else if (!prefix.equals(first)) {
                return files;
            }
        }
        if (files.containsKey(SkillPaths.resolve(prefix, ENTRY_FILE))) {
            return files;
        }
        Map<String, byte[]> stripped = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> entry : files.entrySet()) {
            stripped.put(entry.getKey().substring(prefix.length() + 1), entry.getValue());
        }
        return stripped;
    }

    private byte[] readEntry(ZipInputStream zip, String path) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        long fileSize = 0;
        int read;
        while ((read = zip.read(buffer)) > 0) {
            fileSize += read;
            if (fileSize > properties.maxFileSize().toBytes()) {
                throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private String validateEntryPath(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            throw invalid("path");
        }
        String path = rawName.endsWith("/") ? rawName.substring(0, rawName.length() - 1) : rawName;
        if (path.indexOf('\\') >= 0 || path.indexOf(':') >= 0 || path.startsWith("/")) {
            throw invalid("path: " + path);
        }
        if (path.length() > SkillPaths.MAX_PATH_LENGTH) {
            throw invalid("path: " + path);
        }
        String[] segments = path.split("/", -1);
        if (segments.length > properties.maxPathDepth()) {
            throw invalid("path depth: " + path);
        }
        for (String segment : segments) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
                throw invalid("path: " + path);
            }
        }
        return path;
    }
}

package com.dayixia.ai.skill.importer;

import com.dayixia.ai.skill.api.enums.SkillCandidateStatus;
import com.dayixia.ai.skill.api.model.SkillImportWarningVO;
import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.ai.skill.domain.SkillDocument;
import com.dayixia.ai.skill.importer.model.ParsedSkillAnchor;
import com.dayixia.ai.skill.importer.model.SkillArchiveAnchorContent;
import com.dayixia.ai.skill.importer.model.SkillArchiveEntry;
import com.dayixia.ai.skill.importer.model.SkillArchiveScan;
import com.dayixia.ai.skill.importer.model.SkillArchiveStripped;
import com.dayixia.ai.skill.importer.model.SkillAnchor;
import com.dayixia.ai.skill.importer.model.SkillAnchorIndex;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.fileresource.api.model.ResourceRef;
import com.dayixia.fileresource.api.ResourceStore;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.PushbackInputStream;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * 锚点扫描：以技能说明文件为唯一锚点，从已保存的包资源中产出候选技能。
 *
 * <p>ZIP 按流顺序扫描并有界读取锚点内容，其他条目只排空以执行大小限制；勾选后再重新打开资源解析。
 * 顺序固定：先剥单层包装目录 → 再按批次扫描根裁剪 → 再祖先收敛。
 */
@Component
@RequiredArgsConstructor
public class SkillAnchorScanner {

    /**
     * 未找到技能说明文件的提示码。
     */
    private static final String MISSING_ANCHOR = "MISSING_ANCHOR";
    /**
     * 存在被上层技能目录收敛的嵌套技能。
     */
    private static final String NESTED_SKILL = "NESTED_SKILL";
    /**
     * 扫描根在来源内无命中。
     */
    private static final String SCAN_ROOT_EMPTY = "SCAN_ROOT_EMPTY";
    /**
     * 目录名与说明文件名称不一致。
     */
    private static final String NAME_DIR_MISMATCH = "NAME_DIR_MISMATCH";
    /**
     * 不支持的文件类型被跳过。
     */
    private static final String SKIPPED_FILE = "SKIPPED_FILE";
    /**
     * 忽略的系统生成文件计数。
     */
    private static final String IGNORED_SYSTEM_FILE = "IGNORED_SYSTEM_FILE";

    private final SkillImportProperties properties;
    private final SkillFrontmatterParser frontmatterParser;
    private final ResourceStore resourceStore;

    /**
     * Scans an already persisted package through the storage-independent resource API.
     */
    public SkillAnchorIndex scan(ResourceRef packageRef, String scanRoot) {
        String root = SkillPaths.normalizeRelative(scanRoot);
        try (InputStream input = resourceStore.openRead(packageRef);
             PushbackInputStream source = new PushbackInputStream(input, 4)) {
            if (!SkillArchive.isZip(source)) {
                byte[] content = source.readNBytes((int) properties.maxContentSize().toBytes() + 1);
                if (content.length > properties.maxContentSize().toBytes()) {
                    throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
                }
                return scanMarkdown(content);
            }
            SkillArchiveScan scan = SkillArchive.read(source, properties);
            SkillArchiveStripped stripped = SkillArchive.stripWrapper(scan.entries());
            List<SkillArchiveEntry> scoped = SkillArchive.under(stripped.entries(), root);
            List<SkillImportWarningVO> warnings = new ArrayList<>(scanWarnings(scan, scoped, root));
            return index(scan, scoped, root, stripped.prefix(), warnings);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SKILL_PACKAGE_INVALID, e, "package");
        }
    }

    private SkillAnchorIndex scanMarkdown(byte[] content) {
        String text;
        try {
            text = SkillArchive.decodeStrict(content);
        } catch (CharacterCodingException e) {
            return new SkillAnchorIndex(true, "", List.of(invalid("content")), List.of());
        }
        if (text.indexOf('\0') >= 0) {
            return new SkillAnchorIndex(true, "", List.of(invalid("content")), List.of());
        }
        try {
            SkillDocument document = frontmatterParser.parse(text);
            SkillAnchor anchor = new SkillAnchor("", "", document.frontmatter().name(), 0,
                    SkillCandidateStatus.READY, "", List.of());
            return new SkillAnchorIndex(true, "", List.of(anchor), List.of());
        } catch (BusinessException e) {
            return new SkillAnchorIndex(true, "", List.of(invalid(detailOf(e))), List.of());
        }
    }

    private SkillAnchorIndex index(SkillArchiveScan scan, List<SkillArchiveEntry> scoped, String scanRoot,
                                   String wrapperPrefix, List<SkillImportWarningVO> warnings) {
        List<SkillArchiveEntry> anchorEntries = scoped.stream()
                .filter(entry -> SkillArchive.isAnchor(entry.path()))
                .toList();
        if (anchorEntries.isEmpty()) {
            warnings.add(warning(MISSING_ANCHOR, "", "no " + SkillArchive.ENTRY_FILE + " found"));
            return new SkillAnchorIndex(false, wrapperPrefix, List.of(), List.copyOf(warnings));
        }
        List<String> roots = roots(anchorEntries);
        boolean rootAnchor = roots.size() == 1 && roots.get(0).isEmpty();
        List<SkillAnchor> anchors = new ArrayList<>(roots.size());
        for (String root : roots) {
            anchors.add(anchor(scan, scoped, root, scanRoot, anchorEntries));
        }
        return new SkillAnchorIndex(rootAnchor, wrapperPrefix, List.copyOf(anchors), List.copyOf(warnings));
    }

    /**
     * 计算技能根：根级存在说明文件时整包按单技能；否则取祖先收敛后的锚点父目录。
     */
    private List<String> roots(List<SkillArchiveEntry> anchorEntries) {
        Set<String> parents = new TreeSet<>();
        for (SkillArchiveEntry entry : anchorEntries) {
            parents.add(SkillPaths.parentOf(entry.path()));
        }
        if (parents.contains("")) {
            return List.of("");
        }
        List<String> sorted = parents.stream()
                .sorted(Comparator.comparingInt(SkillAnchorScanner::depth).thenComparing(String::compareTo))
                .toList();
        List<String> roots = new ArrayList<>();
        for (String candidate : sorted) {
            boolean nested = roots.stream().anyMatch(root -> candidate.startsWith(root + "/"));
            if (!nested) {
                roots.add(candidate);
            }
        }
        return List.copyOf(roots);
    }

    private SkillAnchor anchor(SkillArchiveScan scan, List<SkillArchiveEntry> scoped, String root, String scanRoot,
                               List<SkillArchiveEntry> anchorEntries) {
        String anchorPath = SkillPaths.resolve(root, SkillArchive.ENTRY_FILE);
        SkillArchiveEntry anchorEntry = scoped.stream()
                .filter(entry -> SkillArchive.isAnchor(entry.path()) && entry.path().equalsIgnoreCase(anchorPath))
                .findFirst()
                .orElse(null);
        List<SkillImportWarningVO> candidateWarnings = new ArrayList<>();
        String sourcePath = SkillPaths.resolve(scanRoot, root);
        int fileCount = countFiles(scoped, root);
        if (anchorEntry == null) {
            candidateWarnings.add(warning(MISSING_ANCHOR, root, "no " + SkillArchive.ENTRY_FILE + " found"));
            return new SkillAnchor(root, sourcePath, "", fileCount, SkillCandidateStatus.INVALID,
                    "missing " + SkillArchive.ENTRY_FILE, List.copyOf(candidateWarnings));
        }
        boolean nested = anchorEntries.stream()
                .anyMatch(entry -> !entry.path().equalsIgnoreCase(anchorPath)
                        && entry.path().startsWith(root.isEmpty() ? "" : root + "/"));
        if (nested) {
            candidateWarnings.add(warning(NESTED_SKILL, root, "nested skill directories collapsed"));
        }
        ParsedSkillAnchor parsed = parseAnchor(scan, anchorEntry);
        if (parsed.name().isEmpty()) {
            return new SkillAnchor(root, sourcePath, "", fileCount, SkillCandidateStatus.INVALID, parsed.message(),
                    List.copyOf(candidateWarnings));
        }
        String directoryName = root.isEmpty() ? "" : SkillPaths.fileNameOf(root);
        if (!directoryName.isEmpty() && !directoryName.equals(parsed.name())) {
            candidateWarnings.add(warning(NAME_DIR_MISMATCH, root, "directory name differs from frontmatter name"));
        }
        return new SkillAnchor(root, sourcePath, parsed.name(), fileCount, SkillCandidateStatus.READY, "",
                List.copyOf(candidateWarnings));
    }

    private int countFiles(List<SkillArchiveEntry> scoped, String root) {
        String prefix = root.isEmpty() ? "" : root + "/";
        int count = 0;
        for (SkillArchiveEntry entry : scoped) {
            if (!entry.path().startsWith(prefix) || SkillArchive.isAnchor(entry.path())) {
                continue;
            }
            count++;
        }
        return count;
    }

    private ParsedSkillAnchor parseAnchor(SkillArchiveScan scan, SkillArchiveEntry anchor) {
        SkillArchiveAnchorContent content = scan.anchorContents().get(anchor.entryName());
        if (content == null) {
            return new ParsedSkillAnchor("", "missing " + SkillArchive.ENTRY_FILE);
        }
        if (content.tooLarge()) {
            return new ParsedSkillAnchor("", "content size exceeded");
        }
        String text;
        try {
            text = SkillArchive.decodeStrict(content.bytes());
        } catch (CharacterCodingException e) {
            return new ParsedSkillAnchor("", "not valid UTF-8 text");
        }
        if (text.indexOf('\0') >= 0) {
            return new ParsedSkillAnchor("", "not valid text");
        }
        try {
            return new ParsedSkillAnchor(frontmatterParser.parse(text).frontmatter().name(), "");
        } catch (BusinessException e) {
            return new ParsedSkillAnchor("", detailOf(e));
        }
    }

    private List<SkillImportWarningVO> scanWarnings(SkillArchiveScan scan, List<SkillArchiveEntry> scoped,
                                                    String scanRoot) {
        List<SkillImportWarningVO> warnings = new ArrayList<>();
        if (scan.ignoredFiles() > 0) {
            warnings.add(warning(IGNORED_SYSTEM_FILE, "", scan.ignoredFiles() + " system files ignored"));
        }
        if (scan.skippedFiles() > 0) {
            warnings.add(warning(SKIPPED_FILE, "", scan.skippedFiles() + " unsupported files skipped"));
        }
        if (!scanRoot.isEmpty() && scoped.isEmpty()) {
            warnings.add(warning(SCAN_ROOT_EMPTY, scanRoot, "scan root matches no file"));
        }
        for (String directory : anchorFreeDirectories(scoped)) {
            warnings.add(warning(MISSING_ANCHOR, directory, "no " + SkillArchive.ENTRY_FILE + " found"));
        }
        return warnings;
    }

    /**
     * 同层存在文件但没有锚点的目录：按首段分组，未被任何锚点覆盖的目录记为提示项。
     */
    private List<String> anchorFreeDirectories(List<SkillArchiveEntry> scoped) {
        Set<String> directories = new LinkedHashSet<>();
        for (SkillArchiveEntry entry : scoped) {
            String parent = SkillPaths.parentOf(entry.path());
            if (!parent.isEmpty() && parent.indexOf('/') < 0) {
                directories.add(parent);
            }
        }
        List<String> result = new ArrayList<>();
        for (String directory : directories) {
            boolean covered = scoped.stream().anyMatch(entry -> SkillArchive.isAnchor(entry.path())
                    && (entry.path().equalsIgnoreCase(SkillPaths.resolve(directory, SkillArchive.ENTRY_FILE))
                    || entry.path().startsWith(directory + "/")));
            if (!covered) {
                result.add(directory);
            }
        }
        return result;
    }

    private static SkillAnchor invalid(String message) {
        return new SkillAnchor("", "", "", 0, SkillCandidateStatus.INVALID, message, List.of());
    }

    private static String detailOf(BusinessException e) {
        for (Object arg : e.getArgs()) {
            if (arg instanceof String text && !text.isBlank()) {
                return text;
            }
        }
        return e.getErrorCode().name();
    }

    private static int depth(String path) {
        return path.isEmpty() ? 0 : path.split("/").length;
    }

    private static SkillImportWarningVO warning(String code, String path, String message) {
        return new SkillImportWarningVO(code, path, message);
    }
}

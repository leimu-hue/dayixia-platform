package com.dayixia.ai.skill.importer;

import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.ai.skill.importer.model.SkillArchiveAnchorContent;
import com.dayixia.ai.skill.importer.model.SkillArchiveEntry;
import com.dayixia.ai.skill.importer.model.SkillArchiveScan;
import com.dayixia.ai.skill.importer.model.SkillArchiveStripped;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PushbackInputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 技能包的条目规则：ZIP 识别、条目筛选、包装目录剥离与范围裁剪。
 *
 * <p>扫描与物化共用本类，保证「技能根」在两个阶段看到同一套路径空间：先剥单层包装目录、
 * 再按批次扫描根裁剪。顺序不可调换——先裁剪会把共享首段的仓库子目录误判为包装目录剥掉，
 * 技能来源路径随之失真。
 */
public final class SkillArchive {

    /**
     * 入口文件名（技能说明文件，唯一锚点）。
     */
    public static final String ENTRY_FILE = "SKILL.md";
    /**
     * 归档级文件条目硬上限：只挡超大中央目录带来的遍历与元数据内存开销，不是内容策略。
     *
     * <p>不能按 {@code maxFiles} 折算：那是单个技能保留的资源数上限，而多技能仓库包（直链 GitHub
     * zipball）里所有技能的条目加起来必然超过它，按倍数卡会把合法包整批拒掉。单个技能的范围由
     * 裁剪后的技能根单独校验。
     */
    static final int MAX_ARCHIVE_ENTRIES = 10_000;
    /**
     * ZIP 本地文件头魔数。
     */
    private static final byte[] ZIP_MAGIC = {0x50, 0x4B, 0x03, 0x04};
    /**
     * 系统生成文件，直接忽略。
     */
    private static final Set<String> SYSTEM_FILES = Set.of(".DS_Store", "Thumbs.db");
    /**
     * 系统生成目录前缀。
     */
    private static final String SYSTEM_DIR_PREFIX = "__MACOSX/";

    private SkillArchive() {
    }

    public static boolean isZip(PushbackInputStream input) throws IOException {
        byte[] header = input.readNBytes(ZIP_MAGIC.length);
        input.unread(header);
        if (header.length < ZIP_MAGIC.length) {
            return false;
        }
        for (int index = 0; index < ZIP_MAGIC.length; index++) {
            if (header[index] != ZIP_MAGIC[index]) {
                return false;
            }
        }
        return true;
    }

    /**
     * Sequentially scans an archive stream, enforcing limits using actual decompressed bytes.
     * Only bounded anchor documents are retained; all other entry content is drained.
     */
    static SkillArchiveScan read(InputStream source, SkillImportProperties properties) throws IOException {
        List<SkillArchiveEntry> entries = new ArrayList<>();
        Map<String, SkillArchiveAnchorContent> anchors = new LinkedHashMap<>();
        Set<String> normalizedPaths = new HashSet<>();
        long totalSize = 0;
        int fileEntries = 0;
        int ignoredFiles = 0;
        int skippedFiles = 0;
        byte[] buffer = new byte[8192];
        try (ZipInputStream zip = new ZipInputStream(source, StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    zip.closeEntry();
                    continue;
                }
                if (++fileEntries > MAX_ARCHIVE_ENTRIES) {
                    throw invalid("entries");
                }
                String path = entryPath(entry.getName());
                if (!normalizedPaths.add(path.toLowerCase(Locale.ROOT))) {
                    throw invalid("duplicate path: " + path);
                }
                boolean systemFile = isSystemFile(path);
                boolean textFile = hasTextExtension(path, properties);
                if (systemFile) {
                    ignoredFiles++;
                } else if (!textFile) {
                    skippedFiles++;
                }

                boolean anchor = !systemFile && isAnchor(path);
                ByteArrayOutputStream anchorBytes = anchor ? new ByteArrayOutputStream() : null;
                long entrySize = 0;
                boolean anchorTooLarge = false;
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
                    if (anchor) {
                        if (entrySize > properties.maxContentSize().toBytes()) {
                            anchorTooLarge = true;
                        } else {
                            anchorBytes.write(buffer, 0, read);
                        }
                    }
                }
                zip.closeEntry();
                if (!systemFile && textFile) {
                    entries.add(new SkillArchiveEntry(path, entry.getName()));
                }
                if (anchor) {
                    anchors.put(entry.getName(),
                            new SkillArchiveAnchorContent(anchorBytes.toByteArray(), anchorTooLarge));
                }
            }
        }
        return new SkillArchiveScan(List.copyOf(entries), ignoredFiles, skippedFiles, Map.copyOf(anchors));
    }

    /**
     * 剥掉单层包装目录：所有保留路径共享同一首段且首段下无直接说明文件时去掉该首段。
     *
     * <p>GitHub zipball 的 {@code {owner}-{repo}-{sha}} 段在此步移除；被剥前缀由调用方保留，
     * 物化时按原始条目名读取即可拼回。
     *
     * @param entries 保留条目
     * @return 剥包装后的条目与前缀
     */
    static SkillArchiveStripped stripWrapper(List<SkillArchiveEntry> entries) {
        if (entries.isEmpty()) {
            return new SkillArchiveStripped(entries, "");
        }
        String first = firstSegment(entries.get(0).path());
        if (first.isEmpty()) {
            return new SkillArchiveStripped(entries, "");
        }
        for (SkillArchiveEntry entry : entries) {
            if (!first.equals(firstSegment(entry.path()))) {
                return new SkillArchiveStripped(entries, "");
            }
        }
        String prefix = first + "/";
        if (entries.stream().anyMatch(entry -> entry.path().equalsIgnoreCase(prefix + ENTRY_FILE))) {
            return new SkillArchiveStripped(entries, "");
        }
        List<SkillArchiveEntry> stripped = new ArrayList<>(entries.size());
        for (SkillArchiveEntry entry : entries) {
            stripped.add(new SkillArchiveEntry(entry.path().substring(prefix.length()), entry.entryName()));
        }
        return new SkillArchiveStripped(List.copyOf(stripped), prefix);
    }

    /**
     * 按扫描根裁剪条目并去掉前缀。
     *
     * @param entries  剥包装后的条目
     * @param scanRoot 扫描根，空串表示来源根
     * @return 裁剪后的条目；扫描根无命中时为空列表
     */
    static List<SkillArchiveEntry> under(List<SkillArchiveEntry> entries, String scanRoot) {
        if (scanRoot == null || scanRoot.isEmpty()) {
            return entries;
        }
        String prefix = scanRoot + "/";
        List<SkillArchiveEntry> scoped = new ArrayList<>();
        for (SkillArchiveEntry entry : entries) {
            if (entry.path().startsWith(prefix)) {
                scoped.add(new SkillArchiveEntry(entry.path().substring(prefix.length()), entry.entryName()));
            }
        }
        return List.copyOf(scoped);
    }

    /**
     * 判断路径是否为技能说明文件。
     *
     * @param path 相对路径
     * @return 文件名为 {@code SKILL.md}（不区分大小写）时为 true
     */
    static boolean isAnchor(String path) {
        return ENTRY_FILE.equalsIgnoreCase(SkillPaths.fileNameOf(path));
    }

    /**
     * 严格按 UTF-8 解码，拒绝非法字节并去掉 BOM。
     *
     * @param bytes 原始字节
     * @return 文本
     * @throws CharacterCodingException 存在非法 UTF-8 字节
     */
    static String decodeStrict(byte[] bytes) throws CharacterCodingException {
        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        String text = decoder.decode(ByteBuffer.wrap(bytes)).toString();
        return !text.isEmpty() && text.charAt(0) == '\uFEFF' ? text.substring(1) : text;
    }

    /**
     * 扩展名白名单：说明文件始终保留，其余按配置后缀判断。
     *
     * @param path       相对路径
     * @param properties 导入限制配置
     * @return 保留时为 true
     */
    static boolean hasTextExtension(String path, SkillImportProperties properties) {
        return isAnchor(path) || properties.textExtensions().contains(extensionOf(path));
    }

    /**
     * 稳定去重并保持顺序，供同层目录提示使用。
     *
     * @param paths 路径清单
     * @return 去重后的清单
     */
    static List<String> distinct(List<String> paths) {
        Map<String, String> seen = new LinkedHashMap<>();
        for (String path : paths) {
            seen.putIfAbsent(path, path);
        }
        return List.copyOf(seen.keySet());
    }

    private static String extensionOf(String path) {
        String name = SkillPaths.fileNameOf(path);
        int index = name.lastIndexOf('.');
        return index < 0 ? "" : name.substring(index + 1).toLowerCase(Locale.ROOT);
    }

    private static String firstSegment(String path) {
        int index = path.indexOf('/');
        return index < 0 ? "" : path.substring(0, index);
    }

    static boolean isSystemFile(String path) {
        return path.startsWith(SYSTEM_DIR_PREFIX)
                || path.contains("/" + SYSTEM_DIR_PREFIX)
                || SYSTEM_FILES.contains(SkillPaths.fileNameOf(path));
    }

    static String entryPath(String rawName) {
        // Windows 自带压缩（PowerShell Compress-Archive 等）会用反斜杠作条目分隔符。
        // ZIP 规范要求正斜杠；这里先归一化再校验，让常见的 Windows 包也能导入，
        // 同时后续的路径穿越、盘符与空段检查仍在归一化后的路径上执行。
        String name = rawName == null ? "" : rawName.replace('\\', '/');
        String path = name.endsWith("/") ? name.substring(0, name.length() - 1) : name;
        SkillPaths.requireSafe(path);
        return path;
    }

    private static BusinessException invalid(String detail) {
        return new BusinessException(ErrorCode.SKILL_PACKAGE_INVALID, detail);
    }
}

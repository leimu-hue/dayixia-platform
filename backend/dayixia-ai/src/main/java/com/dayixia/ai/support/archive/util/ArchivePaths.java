package com.dayixia.ai.support.archive.util;

import com.dayixia.ai.support.archive.enums.Kind;
import com.dayixia.ai.support.archive.exception.ArchiveException;

import java.nio.file.Path;

/**
 * 校验归档条目路径并安全解析目标路径。
 */
public final class ArchivePaths {

    private ArchivePaths() {
    }

    /**
     * 校验归档条目路径为安全的相对路径。
     *
     * @param rawName   原始条目路径
     * @param maxLength 路径最大长度
     * @return 校验通过的原始路径
     * @throws ArchiveException 路径不安全时抛出
     */
    public static String requireSafeEntryPath(String rawName, int maxLength) {
        if (rawName == null || rawName.isBlank() || rawName.length() > maxLength
                || rawName.startsWith("/") || rawName.indexOf('\\') >= 0 || rawName.indexOf(':') >= 0) {
            throw new ArchiveException(Kind.INVALID, "unsafe archive entry path");
        }
        if (rawName.chars().anyMatch(Character::isISOControl)) {
            throw new ArchiveException(Kind.INVALID, "unsafe archive entry path");
        }
        for (String segment : rawName.split("/", -1)) {
            if (segment.isBlank() || segment.equals(".") || segment.equals("..")) {
                throw new ArchiveException(Kind.INVALID, "unsafe archive entry path");
            }
        }
        return rawName;
    }

    /**
     * 将安全相对路径解析到指定目录内。
     *
     * @param root         目标根目录
     * @param relativePath 已校验的相对路径
     * @return 规范化后的目标路径
     * @throws ArchiveException 目标路径越出根目录时抛出
     */
    public static Path resolveUnder(Path root, String relativePath) {
        String safe = requireSafeEntryPath(relativePath, 4096);
        Path normalizedRoot = root.toAbsolutePath().normalize();
        Path resolved = normalizedRoot.resolve(safe).normalize();
        if (!resolved.startsWith(normalizedRoot)) {
            throw new ArchiveException(Kind.INVALID, "archive entry escaped target directory");
        }
        return resolved;
    }
}

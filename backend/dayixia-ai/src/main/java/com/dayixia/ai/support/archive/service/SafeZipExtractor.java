package com.dayixia.ai.support.archive.service;

import com.dayixia.ai.support.archive.enums.Kind;
import com.dayixia.ai.support.archive.exception.ArchiveException;
import com.dayixia.ai.support.archive.model.ArchiveExtractSummary;
import com.dayixia.ai.support.archive.model.ArchiveLimits;
import com.dayixia.ai.support.archive.util.ArchivePaths;
import com.dayixia.ai.support.archive.util.ArchiveStreams;

import java.io.IOException;
import java.io.InputStream;
import java.io.PushbackInputStream;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 按归档限制安全解压 ZIP 文件，并在失败时清理本次生成的文件。
 */
public class SafeZipExtractor {

    static final int MAX_ARCHIVE_ENTRIES = 10_000;
    private static final int MAX_PATH_LENGTH = 4096;
    private static final int BUFFER_SIZE = 8192;

    /**
     * 将 ZIP 文件安全解压到目标目录。
     *
     * @param zipFile  待解压的 ZIP 文件
     * @param targetDir 解压目标目录
     * @param limits   解压限制
     * @return 解压文件数量、总字节数及剥离的公共顶层目录
     * @throws ArchiveException 文件无效、路径不安全或超出限制时抛出
     */
    public ArchiveExtractSummary extract(Path zipFile, Path targetDir, ArchiveLimits limits) {
        if (zipFile == null || targetDir == null || Files.isSymbolicLink(zipFile) || !Files.isRegularFile(zipFile)) {
            throw new ArchiveException(Kind.INVALID, "archive file is missing");
        }
        if (Files.isSymbolicLink(targetDir)) {
            throw new ArchiveException(Kind.INVALID, "target directory must not be a symbolic link");
        }
        try {
            long zipBytes = Files.size(zipFile);
            if (zipBytes <= 0) {
                throw new ArchiveException(Kind.INVALID, "archive is empty");
            }
            if (zipBytes > limits.maxZipBytes()) {
                throw new ArchiveException(Kind.TOO_LARGE, "archive byte limit exceeded");
            }
            try (PushbackInputStream input = new PushbackInputStream(Files.newInputStream(zipFile), 4)) {
                if (!ArchiveStreams.isZip(input)) {
                    throw new ArchiveException(Kind.INVALID, "ZIP signature is invalid");
                }
            }
            rejectUnixSpecialEntries(zipFile);
            List<EntryInfo> entries = inspect(zipFile, limits);
            String prefix = commonTopLevelPrefix(entries);
            boolean targetExisted = Files.exists(targetDir, LinkOption.NOFOLLOW_LINKS);
            Files.createDirectories(targetDir);
            Path root = targetDir.toRealPath();
            List<Path> created = new ArrayList<>();
            long total = 0;
            int fileCount = 0;
            try (ZipFile zip = new ZipFile(zipFile.toFile())) {
                for (EntryInfo info : entries) {
                    ZipEntry entry = zip.getEntry(info.name());
                    String relative = stripPrefix(info.path(), prefix);
                    if (relative.isEmpty()) {
                        continue;
                    }
                    if (entry.isDirectory()) {
                        ensureDirectories(root, ArchivePaths.resolveUnder(root, relative), created);
                        continue;
                    }
                    if (++fileCount > limits.maxFiles()) {
                        throw new ArchiveException(Kind.TOO_LARGE, "archive file count exceeded");
                    }
                    Path output = ArchivePaths.resolveUnder(root, relative);
                    ensureDirectories(root, output.getParent(), created);
                    long written = copyEntry(zip.getInputStream(entry), output, limits, total, created);
                    total += written;
                    if (total > limits.maxExtractedBytes()) {
                        throw new ArchiveException(Kind.TOO_LARGE, "extracted byte limit exceeded");
                    }
                }
            } catch (RuntimeException | IOException e) {
                cleanup(created, targetDir, targetExisted, e);
                if (e instanceof ArchiveException archiveException) {
                    throw archiveException;
                }
                throw new ArchiveException(Kind.INVALID, "archive extraction failed", e);
            }
            return new ArchiveExtractSummary(fileCount, total, prefix);
        } catch (IOException e) {
            throw new ArchiveException(Kind.INVALID, "archive could not be read", e);
        }
    }

    private static List<EntryInfo> inspect(Path zipPath, ArchiveLimits limits) throws IOException {
        List<EntryInfo> entries = new ArrayList<>();
        Set<String> names = new HashSet<>();
        try (ZipFile zip = new ZipFile(zipPath.toFile())) {
            var enumeration = zip.entries();
            while (enumeration.hasMoreElements()) {
                if (entries.size() >= MAX_ARCHIVE_ENTRIES) {
                    throw new ArchiveException(Kind.TOO_LARGE, "archive entry count exceeded");
                }
                ZipEntry entry = enumeration.nextElement();
                String raw = entry.getName();
                String path = entry.isDirectory() && raw.endsWith("/")
                        ? raw.substring(0, raw.length() - 1) : raw;
                ArchivePaths.requireSafeEntryPath(path, MAX_PATH_LENGTH);
                if (!names.add(path.toLowerCase(Locale.ROOT))) {
                    throw new ArchiveException(Kind.INVALID, "duplicate archive entry path");
                }
                if (!entry.isDirectory() && entry.getSize() > limits.maxSingleFileBytes()) {
                    throw new ArchiveException(Kind.TOO_LARGE, "archive file size exceeded");
                }
                entries.add(new EntryInfo(raw, path, entry.isDirectory()));
            }
        }
        if (entries.isEmpty() || entries.stream().allMatch(EntryInfo::directory)) {
            throw new ArchiveException(Kind.INVALID, "archive has no files");
        }
        return entries;
    }

    private static void rejectUnixSpecialEntries(Path zipPath) throws IOException {
        try (RandomAccessFile zip = new RandomAccessFile(zipPath.toFile(), "r")) {
            long fileLength = zip.length();
            int tailLength = (int) Math.min(fileLength, 65_557);
            byte[] tail = new byte[tailLength];
            zip.seek(fileLength - tailLength);
            zip.readFully(tail);
            int eocdIndex = findEndOfCentralDirectory(tail);
            if (eocdIndex < 0) {
                throw new ArchiveException(Kind.INVALID, "ZIP central directory is missing");
            }
            long eocdOffset = fileLength - tailLength + eocdIndex;
            int entryCount = unsignedShort(tail, eocdIndex + 10);
            long centralSize = unsignedInt(tail, eocdIndex + 12);
            long centralOffset = unsignedInt(tail, eocdIndex + 16);
            if (entryCount == 0xffff || centralSize == 0xffffffffL || centralOffset == 0xffffffffL
                    || centralOffset + centralSize > eocdOffset) {
                throw new ArchiveException(Kind.INVALID, "unsupported ZIP directory format");
            }
            long centralEnd = centralOffset + centralSize;
            zip.seek(centralOffset);
            byte[] header = new byte[46];
            for (int i = 0; i < entryCount; i++) {
                if (zip.getFilePointer() + header.length > centralEnd) {
                    throw new ArchiveException(Kind.INVALID, "invalid ZIP central directory");
                }
                zip.readFully(header);
                if (unsignedInt(header, 0) != 0x02014b50L) {
                    throw new ArchiveException(Kind.INVALID, "invalid ZIP central directory");
                }
                int platform = unsignedShort(header, 4) >>> 8;
                long externalAttributes = unsignedInt(header, 38);
                int fileType = (int) ((externalAttributes >>> 16) & 0xf000);
                if (platform == 3 && fileType != 0 && fileType != 0x8000 && fileType != 0x4000) {
                    throw new ArchiveException(Kind.INVALID, "special ZIP entry is not allowed");
                }
                int nameLength = unsignedShort(header, 28);
                int extraLength = unsignedShort(header, 30);
                int commentLength = unsignedShort(header, 32);
                long next = zip.getFilePointer() + nameLength + extraLength + commentLength;
                if (next > centralEnd) {
                    throw new ArchiveException(Kind.INVALID, "invalid ZIP entry metadata");
                }
                zip.seek(next);
            }
            if (zip.getFilePointer() != centralEnd) {
                throw new ArchiveException(Kind.INVALID, "invalid ZIP central directory length");
            }
        }
    }

    private static int findEndOfCentralDirectory(byte[] zip) {
        for (int offset = zip.length - 22; offset >= 0; offset--) {
            if (unsignedInt(zip, offset) == 0x06054b50L) {
                int commentLength = unsignedShort(zip, offset + 20);
                if (offset + 22 + commentLength == zip.length) {
                    return offset;
                }
            }
        }
        return -1;
    }

    private static int unsignedShort(byte[] bytes, int offset) {
        return (bytes[offset] & 0xff) | ((bytes[offset + 1] & 0xff) << 8);
    }

    private static long unsignedInt(byte[] bytes, int offset) {
        return (bytes[offset] & 0xffL)
                | ((bytes[offset + 1] & 0xffL) << 8)
                | ((bytes[offset + 2] & 0xffL) << 16)
                | ((bytes[offset + 3] & 0xffL) << 24);
    }

    private static String commonTopLevelPrefix(List<EntryInfo> entries) {
        String prefix = null;
        for (EntryInfo entry : entries) {
            String path = entry.path();
            if (entry.directory() && path.indexOf('/') < 0) {
                continue;
            }
            int separator = path.indexOf('/');
            if (separator <= 0) {
                return "";
            }
            String first = path.substring(0, separator);
            if (prefix == null) {
                prefix = first;
            } else if (!prefix.equals(first)) {
                return "";
            }
        }
        return prefix == null ? "" : prefix + "/";
    }

    private static String stripPrefix(String path, String prefix) {
        return prefix.isEmpty() ? path : path.equals(prefix.substring(0, prefix.length() - 1))
                ? "" : path.substring(prefix.length());
    }

    private static void ensureDirectories(Path root, Path directory, List<Path> created) throws IOException {
        if (directory == null || directory.equals(root)) {
            return;
        }
        Path relative = root.relativize(directory);
        Path current = root;
        for (Path segment : relative) {
            current = current.resolve(segment);
            if (Files.exists(current, LinkOption.NOFOLLOW_LINKS)) {
                if (Files.isSymbolicLink(current) || !Files.isDirectory(current, LinkOption.NOFOLLOW_LINKS)) {
                    throw new ArchiveException(Kind.INVALID, "unsafe target directory");
                }
            } else {
                Files.createDirectory(current);
                created.add(current);
            }
        }
    }

    private static long copyEntry(InputStream input, Path output, ArchiveLimits limits, long currentTotal,
                                 List<Path> created) throws IOException {
        long fileBytes = 0;
        byte[] buffer = new byte[BUFFER_SIZE];
        try (input; var stream = Files.newOutputStream(output, StandardOpenOption.CREATE_NEW,
                StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS)) {
            created.add(output);
            int read;
            while ((read = input.read(buffer)) != -1) {
                if (read == 0) {
                    continue;
                }
                fileBytes += read;
                if (fileBytes > limits.maxSingleFileBytes()) {
                    throw new ArchiveException(Kind.TOO_LARGE, "single file size exceeded");
                }
                if (currentTotal + fileBytes > limits.maxExtractedBytes()) {
                    throw new ArchiveException(Kind.TOO_LARGE, "extracted byte limit exceeded");
                }
                stream.write(buffer, 0, read);
            }
        }
        return fileBytes;
    }

    private static void cleanup(List<Path> created, Path targetDir, boolean targetExisted, Throwable failure) {
        for (int i = created.size() - 1; i >= 0; i--) {
            try {
                Files.deleteIfExists(created.get(i));
            } catch (IOException cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            }
        }
        if (!targetExisted) {
            try {
                Files.deleteIfExists(targetDir);
            } catch (IOException cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            }
        }
    }

    private record EntryInfo(String name, String path, boolean directory) {
    }
}

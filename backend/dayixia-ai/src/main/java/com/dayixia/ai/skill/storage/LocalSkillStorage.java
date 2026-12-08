package com.dayixia.ai.skill.storage;

import com.dayixia.ai.skill.config.SkillStorageProperties;
import com.dayixia.ai.skill.domain.StoredPackage;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.*;
import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * 本地磁盘技能文件存储。
 *
 * <p>每次写入先在 {@code .staging/{uuid}} 组装，再原子移动到 {@code {技能名}/{revision}-{uuid}}，
 * 数据库索引提交前旧目录始终可用。读取按索引路径解析并校验规范化结果仍在存储根内，
 * 符号链接一律拒绝，避免路径穿越。
 */
@Component
public class LocalSkillStorage implements SkillStorage {

    /**
     * 入口文件名。
     */
    private static final String ENTRY_FILE = "SKILL.md";
    /**
     * 临时目录名。
     */
    private static final String STAGING_DIR = ".staging";
    /**
     * 相对路径长度上限。
     */
    private static final int MAX_PATH_LENGTH = 255;
    /**
     * 相对路径层级上限。
     */
    private static final int MAX_PATH_DEPTH = 5;

    private final Path root;
    private final Path realRoot;

    public LocalSkillStorage(SkillStorageProperties properties) {
        this.root = Path.of(properties.root()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
            this.realRoot = root.toRealPath();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot prepare skill storage root: " + root, e);
        }
        if (!Files.isWritable(realRoot)) {
            throw new IllegalStateException("Skill storage root is not writable: " + root);
        }
    }

    private static void deleteTree(Path target) throws IOException {
        if (!Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(target)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    private static void requireRelative(String path) {
        if (path == null || path.isBlank() || path.length() > MAX_PATH_LENGTH) {
            throw new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, String.valueOf(path));
        }
        if (path.indexOf('\\') >= 0 || path.indexOf(':') >= 0 || path.startsWith("/")) {
            throw new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, path);
        }
        String[] segments = path.split("/", -1);
        if (segments.length > MAX_PATH_DEPTH) {
            throw new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, path);
        }
        for (String segment : segments) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
                throw new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, path);
            }
        }
    }

    @Override
    public StoredPackage store(String skillName, int revision, Map<String, byte[]> files) {
        if (files == null || files.isEmpty() || !files.containsKey(ENTRY_FILE)) {
            throw new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, ENTRY_FILE);
        }
        requireRelative(skillName);
        String uuid = UUID.randomUUID().toString().replace("-", "");
        Path staging = root.resolve(STAGING_DIR).resolve(uuid);
        try {
            Files.createDirectories(staging);
            int resourceCount = 0;
            int totalSize = 0;
            for (Map.Entry<String, byte[]> entry : files.entrySet()) {
                requireRelative(entry.getKey());
                Path target = staging.resolve(entry.getKey()).normalize();
                if (!target.startsWith(staging)) {
                    throw new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, entry.getKey());
                }
                Files.createDirectories(target.getParent());
                Files.write(target, entry.getValue());
                totalSize += entry.getValue().length;
                if (!ENTRY_FILE.equals(entry.getKey())) {
                    resourceCount++;
                }
            }
            Path target = root.resolve(skillName).resolve(revision + "-" + uuid);
            Files.createDirectories(target.getParent());
            Files.move(staging, target, StandardCopyOption.ATOMIC_MOVE);
            return new StoredPackage(skillName + "/" + revision + "-" + uuid, resourceCount, totalSize);
        } catch (IOException e) {
            deleteQuietly(staging);
            throw new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, e);
        } catch (RuntimeException e) {
            deleteQuietly(staging);
            throw e;
        }
    }

    @Override
    public byte[] read(String storageKey, String relativePath) {
        requireRelative(storageKey);
        requireRelative(relativePath);
        Path base = root.resolve(storageKey).normalize();
        Path target = base.resolve(relativePath).normalize();
        if (!base.startsWith(root) || !target.startsWith(base)) {
            throw new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, relativePath);
        }
        try {
            Path real = target.toRealPath();
            if (!real.startsWith(realRoot)) {
                throw new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, relativePath);
            }
            return Files.readAllBytes(real);
        } catch (NoSuchFileException e) {
            throw new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, e, relativePath);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, e, relativePath);
        }
    }

    @Override
    public void delete(String storageKey) {
        requireRelative(storageKey);
        Path target = root.resolve(storageKey).normalize();
        if (!target.startsWith(root) || target.equals(root)) {
            throw new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, storageKey);
        }
        try {
            deleteTree(target);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, e, storageKey);
        }
    }

    private void deleteQuietly(Path target) {
        try {
            deleteTree(target);
        } catch (IOException ignored) {
            // 清理失败不覆盖原始异常：孤儿目录由运维按「数据库未引用的目录」处理
        }
    }
}

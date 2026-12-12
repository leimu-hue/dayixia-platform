package com.dayixia.ai.skill.staging.storage;

import com.dayixia.ai.skill.config.SkillStagingProperties;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 本地磁盘暂存存储。
 *
 * <p>目录布局固定为 {@code {暂存根}/{批次标识}/source.bin}，批次标识由服务端生成并在此二次校验为
 * 32 位小写十六进制，任何来自请求的标识都不会被拼进路径。取源失败会整批删除目录，因此不需要
 * 中间文件与原子重命名：不完整文件不会被读取。
 */
@Component
public class LocalStagingStorage {

    /**
     * 来源包落盘文件名；真实文件名只用于上传展示与单文件技能命名校验，不参与目录布局。
     */
    private static final String ARCHIVE_FILE = "source.bin";
    /**
     * 批次标识格式：32 位小写十六进制 UUID。
     */
    private static final Pattern BATCH_ID = Pattern.compile("^[0-9a-f]{32}$");

    private final Path root;
    private final long maxTotalBytes;
    private final Map<String, Long> reservations = new HashMap<>();

    public LocalStagingStorage(SkillStagingProperties properties) {
        this.root = Path.of(properties.root()).toAbsolutePath().normalize();
        this.maxTotalBytes = properties.maxTotalBytes().toBytes();
        Path realRoot;
        try {
            Files.createDirectories(root);
            realRoot = root.toRealPath();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot prepare skill staging root: " + root, e);
        }
        if (!Files.isWritable(realRoot)) {
            throw new IllegalStateException("Skill staging root is not writable: " + root);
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

    public Path createBatchArchive(String batchId) {
        Path directory = batchDirectory(batchId);
        try {
            Files.createDirectories(directory);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SKILL_STAGING_ERROR, e, batchId);
        }
        return directory.resolve(ARCHIVE_FILE);
    }

    public void deleteBatch(String batchId) {
        try {
            deleteTree(batchDirectory(batchId));
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SKILL_STAGING_ERROR, e, batchId);
        }
    }

    /**
     * 预留单批最大下载空间，避免并发准备同时通过总容量检查。
     *
     * <p>预留额覆盖当前下载器允许写入的最大包大小。已写入的预留批次按实际字节计数，未写入部分
     * 按预留字节计数，避免对同一批次重复计算。
     *
     * @param batchId 批次标识
     * @param bytes   本批次最大可能落盘字节数
     */
    public synchronized void reserveBatch(String batchId, long bytes) {
        batchDirectory(batchId);
        if (bytes <= 0 || bytes > maxTotalBytes || reservations.containsKey(batchId)) {
            throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
        }

        long used = utilizedBytes();
        if (used > maxTotalBytes) {
            throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
        }
        long available = maxTotalBytes - used;
        for (Map.Entry<String, Long> reservation : reservations.entrySet()) {
            long actual = Math.min(sizeOf(batchDirectory(reservation.getKey())), reservation.getValue());
            long remaining = reservation.getValue() - actual;
            if (remaining > available) {
                throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
            }
            available -= remaining;
        }
        if (bytes > available) {
            throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
        }
        reservations.put(batchId, bytes);
    }

    /**
     * 释放批次空间预留；已落盘的残留文件仍会计入实际占用。
     *
     * @param batchId 批次标识
     */
    public synchronized void releaseBatchReservation(String batchId) {
        reservations.remove(batchId);
    }

    public synchronized long utilizedBytes() {
        return sizeOf(root);
    }

    private Path batchDirectory(String batchId) {
        if (batchId == null || !BATCH_ID.matcher(batchId).matches()) {
            throw new BusinessException(ErrorCode.SKILL_STAGING_ERROR, String.valueOf(batchId));
        }
        return root.resolve(batchId);
    }

    private long sizeOf(Path target) {
        if (!Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS)) {
            return 0;
        }
        try (Stream<Path> paths = Files.walk(target, 2)) {
            return paths.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    .mapToLong(LocalStagingStorage::bytesOf)
                    .sum();
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SKILL_STAGING_ERROR, e, target.getFileName().toString());
        }
    }

    private static long bytesOf(Path path) {
        try {
            return Files.size(path);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SKILL_STAGING_ERROR, e, path.getFileName().toString());
        }
    }
}

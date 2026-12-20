package com.dayixia.ai.workspace.service;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.EnumSet;

/**
 * 项目目录有界大小遍历：不跟随符号链接，累计普通文件字节数，超限立即终止。
 */
@Slf4j
@Service
public class ProjectDataSizeChecker {

    /**
     * 校验目录累计大小不超过上限。
     *
     * @param root     项目目录根
     * @param maxBytes 最大字节数
     * @throws BusinessException 超限或遍历异常
     */
    public void assertWithinLimit(Path root, long maxBytes) {
        if (root == null || !Files.exists(root, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        if (Files.isSymbolicLink(root)) {
            return;
        }
        long[] total = {0L};
        try {
            Files.walkFileTree(root, EnumSet.noneOf(FileVisitOption.class), Integer.MAX_VALUE,
                    new SimpleFileVisitor<>() {
                        @Override
                        public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                            if (attrs.isSymbolicLink() || !attrs.isRegularFile()) {
                                return FileVisitResult.CONTINUE;
                            }
                            total[0] += attrs.size();
                            if (total[0] > maxBytes) {
                                throw new BusinessException(ErrorCode.PROJECT_DATA_TOO_LARGE);
                            }
                            return FileVisitResult.CONTINUE;
                        }

                        @Override
                        public FileVisitResult visitFileFailed(Path file, IOException exc) throws IOException {
                            if (exc != null) {
                                throw exc;
                            }
                            return FileVisitResult.CONTINUE;
                        }
                    });
        } catch (BusinessException e) {
            throw e;
        } catch (IOException e) {
            log.error("Failed to measure project directory size root={}", root, e);
            throw new BusinessException(ErrorCode.SYSTEM_BUSY, e);
        }
    }
}

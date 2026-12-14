package com.dayixia.ai.tool.support;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Set;
import java.util.function.Predicate;

/**
 * 工作区文件遍历：跳过依赖与构建目录，限制最大深度与扫描文件数。
 */
public final class FileTraversal {

    /**
     * 依赖与构建目录：搜索与查找一律跳过。
     */
    private static final Set<String> SKIPPED_DIRECTORIES = Set.of(
            ".git", ".svn", ".hg", "node_modules", "target", "build", "dist", "out",
            ".gradle", ".idea", ".vscode", "coverage", ".next", ".nuxt", "vendor", "bin", "obj");

    private FileTraversal() {
    }

    /**
     * 遍历目录下的文件。
     *
     * @param start    起始目录
     * @param maxDepth 最大深度，{@code 1} 表示只看直接子项
     * @param maxFiles 最多访问的文件数
     * @param visitor  文件访问器，返回 false 立即终止遍历
     * @return 实际访问的文件数
     * @throws IOException 目录读取失败
     */
    public static int walk(Path start, int maxDepth, int maxFiles, Predicate<Path> visitor) throws IOException {
        int[] visited = new int[1];
        Files.walkFileTree(start, Set.of(), maxDepth, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                if (!dir.equals(start) && SKIPPED_DIRECTORIES.contains(dir.getFileName().toString())) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                if (!attrs.isRegularFile()) {
                    return FileVisitResult.CONTINUE;
                }
                if (visited[0] >= maxFiles) {
                    return FileVisitResult.TERMINATE;
                }
                visited[0]++;
                return visitor.test(file) ? FileVisitResult.CONTINUE : FileVisitResult.TERMINATE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException exc) {
                return FileVisitResult.CONTINUE;
            }
        });
        return visited[0];
    }
}

package com.dayixia.ai.workspace.support;

import org.jspecify.annotations.NonNull;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.EnumSet;
import java.util.regex.Pattern;

/**
 * 工作区目录清理与错误摘要脱敏工具。
 */
public final class WorkspaceFileSupport {

    private static final Pattern SECRET_PATTERN = Pattern.compile(
            "(?i)(api[_-]?key|token|secret|password|authorization)\\s*[:=]\\s*\\S+");
    private static final int MAX_SUMMARY_LENGTH = 255;

    private WorkspaceFileSupport() {
    }

    /**
     * 不跟随符号链接递归删除目录或文件；不存在视为成功。
     *
     * @param path 待删除路径
     * @throws IOException 删除失败
     */
    public static void deleteRecursivelyNoFollow(Path path) throws IOException {
        if (path == null || !Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        if (Files.isSymbolicLink(path) || !Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
            Files.deleteIfExists(path);
            return;
        }
        Files.walkFileTree(path, EnumSet.noneOf(FileVisitOption.class), Integer.MAX_VALUE,
                new SimpleFileVisitor<>() {
                    @Override
                    public @NonNull FileVisitResult visitFile(@NonNull Path file, @NonNull BasicFileAttributes attrs) throws IOException {
                        Files.deleteIfExists(file);
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public @NonNull FileVisitResult postVisitDirectory(@NonNull Path dir, IOException exc) throws IOException {
                        if (exc != null) {
                            throw exc;
                        }
                        Files.deleteIfExists(dir);
                        return FileVisitResult.CONTINUE;
                    }
                });
    }

    /**
     * 删除路径（若存在），不跟随符号链接。
     *
     * @param path 路径
     * @throws IOException 删除失败
     */
    public static void deleteIfExistsNoFollow(Path path) throws IOException {
        if (path != null && Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
            Files.deleteIfExists(path);
        }
    }

    /**
     * 生成脱敏错误摘要：去除控制字符、掩码敏感字段、截断 255 字符。
     *
     * @param raw 原始异常消息
     * @return 可写入数据库与日志的摘要
     */
    public static String sanitizeSummary(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder(raw.length());
        for (int index = 0; index < raw.length(); index++) {
            char ch = raw.charAt(index);
            if (Character.isISOControl(ch)) {
                if (ch == '\n' || ch == '\r' || ch == '\t') {
                    builder.append(' ');
                }
                continue;
            }
            builder.append(ch);
        }
        String value = builder.toString().replaceAll("\\s+", " ").trim();
        value = SECRET_PATTERN.matcher(value).replaceAll("$1=****");
        if (value.length() > MAX_SUMMARY_LENGTH) {
            value = value.substring(0, MAX_SUMMARY_LENGTH);
        }
        return value;
    }
}

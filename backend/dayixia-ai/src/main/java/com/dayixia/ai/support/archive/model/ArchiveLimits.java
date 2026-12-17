package com.dayixia.ai.support.archive.model;

import java.time.Duration;
import java.util.List;
import java.util.Locale;

/**
 * 归档下载、解压和网络访问限制。
 *
 * @param maxZipBytes         压缩包最大字节数
 * @param maxExtractedBytes   解压后最大总字节数
 * @param maxFiles            最大文件数
 * @param maxSingleFileBytes  单个文件最大字节数
 * @param connectTimeout      连接超时时间
 * @param readTimeout         读取超时时间
 * @param totalTimeout        单次操作总超时时间
 * @param maxRedirects        最大重定向次数
 * @param allowedHosts        允许访问的主机名
 * @param allowLocalAddress   是否允许访问本地地址
 * @param userAgent           请求使用的 User-Agent
 */
public record ArchiveLimits(
        long maxZipBytes,
        long maxExtractedBytes,
        int maxFiles,
        long maxSingleFileBytes,
        Duration connectTimeout,
        Duration readTimeout,
        Duration totalTimeout,
        int maxRedirects,
        List<String> allowedHosts,
        boolean allowLocalAddress,
        String userAgent) {

    public ArchiveLimits {
        if (maxZipBytes <= 0 || maxExtractedBytes <= 0 || maxFiles <= 0 || maxSingleFileBytes <= 0) {
            throw new IllegalArgumentException("Archive size and file limits must be positive");
        }
        if (!isPositive(connectTimeout) || !isPositive(readTimeout) || !isPositive(totalTimeout)) {
            throw new IllegalArgumentException("Archive timeouts must be positive");
        }
        if (maxRedirects < 0 || allowedHosts == null || allowedHosts.isEmpty()) {
            throw new IllegalArgumentException("Redirect limit and allowed hosts are required");
        }
        allowedHosts = allowedHosts.stream().filter(host -> host != null && !host.isBlank())
                .map(host -> host.trim().toLowerCase(Locale.ROOT)).distinct().toList();
        if (allowedHosts.isEmpty()) {
            throw new IllegalArgumentException("Allowed hosts are required");
        }
        if (userAgent == null || userAgent.isBlank() || userAgent.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("User-Agent is required and must not contain control characters");
        }
        userAgent = userAgent.trim();
    }

    private static boolean isPositive(Duration value) {
        return value != null && !value.isNegative() && !value.isZero();
    }
}

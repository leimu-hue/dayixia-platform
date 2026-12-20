package com.dayixia.ai.workspace.config;

import com.dayixia.ai.support.archive.model.ArchiveLimits;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 项目导入限制配置。
 *
 * @param maxZipBytes         上传 zip 与下载包大小上限（字节）
 * @param maxExtractedBytes   解压后总大小上限（字节）
 * @param maxFiles            解压后文件数上限
 * @param maxSingleFileBytes  解压后单文件大小上限（字节）
 * @param connectTimeout      下载连接超时
 * @param readTimeout         下载读取超时
 * @param maxRedirects        最大重定向次数
 * @param totalTimeout        单次导入总超时
 * @param allowedHosts        允许访问的远端主机名
 * @param allowLocalAddress   是否允许访问本地地址
 * @param userAgent           下载请求 User-Agent
 */
public record ProjectImportProperties(
        Long maxZipBytes,
        Long maxExtractedBytes,
        Integer maxFiles,
        Long maxSingleFileBytes,
        Duration connectTimeout,
        Duration readTimeout,
        Integer maxRedirects,
        Duration totalTimeout,
        List<String> allowedHosts,
        Boolean allowLocalAddress,
        String userAgent) {

    private static final long DEFAULT_MAX_ZIP_BYTES = 52_428_800L;
    private static final long DEFAULT_MAX_EXTRACTED_BYTES = 104_857_600L;
    private static final int DEFAULT_MAX_FILES = 5_000;
    private static final long DEFAULT_MAX_SINGLE_FILE_BYTES = 10_485_760L;
    private static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration DEFAULT_READ_TIMEOUT = Duration.ofSeconds(180);
    private static final int DEFAULT_MAX_REDIRECTS = 3;
    private static final Duration DEFAULT_TOTAL_TIMEOUT = Duration.ofMinutes(5);
    private static final List<String> DEFAULT_ALLOWED_HOSTS =
            List.of("github.com", "api.github.com", "codeload.github.com");
    private static final String DEFAULT_USER_AGENT = "dayixia-project-importer/1.0";

    public ProjectImportProperties {
        maxZipBytes = positive(maxZipBytes, DEFAULT_MAX_ZIP_BYTES);
        maxExtractedBytes = positive(maxExtractedBytes, DEFAULT_MAX_EXTRACTED_BYTES);
        maxFiles = positive(maxFiles, DEFAULT_MAX_FILES);
        maxSingleFileBytes = positive(maxSingleFileBytes, DEFAULT_MAX_SINGLE_FILE_BYTES);
        connectTimeout = positive(connectTimeout, DEFAULT_CONNECT_TIMEOUT);
        readTimeout = positive(readTimeout, DEFAULT_READ_TIMEOUT);
        maxRedirects = maxRedirects == null || maxRedirects < 0 ? DEFAULT_MAX_REDIRECTS : maxRedirects;
        totalTimeout = positive(totalTimeout, DEFAULT_TOTAL_TIMEOUT);
        allowedHosts = hosts(allowedHosts);
        allowLocalAddress = allowLocalAddress != null && allowLocalAddress;
        userAgent = userAgent == null || userAgent.isBlank() ? DEFAULT_USER_AGENT : userAgent.trim();
    }

    /**
     * 转为归档解析限制模型。
     *
     * @return 归档限制
     */
    public ArchiveLimits archiveLimits() {
        return new ArchiveLimits(maxZipBytes, maxExtractedBytes, maxFiles, maxSingleFileBytes,
                connectTimeout, readTimeout, totalTimeout, maxRedirects, allowedHosts,
                allowLocalAddress, userAgent);
    }

    private static long positive(Long value, long fallback) {
        return value == null || value <= 0 ? fallback : value;
    }

    private static int positive(Integer value, int fallback) {
        return value == null || value <= 0 ? fallback : value;
    }

    private static Duration positive(Duration value, Duration fallback) {
        return value == null || value.isZero() || value.isNegative() ? fallback : value;
    }

    private static List<String> hosts(List<String> values) {
        if (values == null || values.isEmpty()) {
            return DEFAULT_ALLOWED_HOSTS;
        }
        List<String> normalized = new ArrayList<>();
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                String host = value.trim().toLowerCase(Locale.ROOT);
                if (!normalized.contains(host)) {
                    normalized.add(host);
                }
            }
        }
        return normalized.isEmpty() ? DEFAULT_ALLOWED_HOSTS : List.copyOf(normalized);
    }
}

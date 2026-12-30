package com.dayixia.ai.skill.config;

import com.dayixia.ai.support.archive.model.ArchiveLimits;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 技能导入限制配置（dayixia.ai.skill.import.*）。
 *
 * <p>所有项都有默认值，缺失或越界一律回落到默认值，不改变启动条件；
 * 远程允许列表为空时回落到默认 GitHub 域名，且统一小写去空白后比较。
 * {@code githubToken} 为空表示匿名访问（每小时 60 次），配置后按该 token 的配额走；
 * 该值应从环境变量注入，不进仓库。
 * {@code allowLocalAddress} 只供开发画像使用：本机加速代理会把 GitHub 域名指到 127.0.0.1，
 * 生产必须保持 {@code false}（默认值），否则导入接口会退化成内网探测入口。
 */
@ConfigurationProperties(prefix = "dayixia.ai.skill.import")
public record SkillImportProperties(
        DataSize maxPackageSize,
        DataSize maxExtractedSize,
        DataSize maxFileSize,
        DataSize maxContentSize,
        Integer maxFiles,
        Integer maxPathDepth,
        Duration connectTimeout,
        Duration readTimeout,
        Integer maxRedirects,
        List<String> allowedHosts,
        Boolean allowLocalAddress,
        String githubApiBaseUrl,
        String githubToken,
        String userAgent,
        List<String> textExtensions,
        Integer maxCandidates,
        Integer maxBatchSize) {

    /**
     * 上传包 / 远程下载总大小上限。
     */
    private static final DataSize DEFAULT_MAX_PACKAGE_SIZE = DataSize.ofMegabytes(10);
    /**
     * 解压后总大小上限。
     */
    private static final DataSize DEFAULT_MAX_EXTRACTED_SIZE = DataSize.ofMegabytes(10);
    /**
     * 单个资源文件上限。
     */
    private static final DataSize DEFAULT_MAX_FILE_SIZE = DataSize.ofMegabytes(1);
    /**
     * 指令正文上限。
     */
    private static final DataSize DEFAULT_MAX_CONTENT_SIZE = DataSize.ofKilobytes(256);
    /**
     * 保留的资源文件数上限。
     */
    private static final int DEFAULT_MAX_FILES = 200;
    /**
     * 资源路径层级上限。
     */
    private static final int DEFAULT_MAX_PATH_DEPTH = 5;
    /**
     * 连接超时。
     */
    private static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(5);
    /**
     * 读取超时：GitHub zipball 下载加解压解析可能超过一分钟。
     */
    private static final Duration DEFAULT_READ_TIMEOUT = Duration.ofSeconds(180);
    /**
     * 最大重定向次数。
     */
    private static final int DEFAULT_MAX_REDIRECTS = 3;
    /**
     * 重定向次数硬上限，防止配置把逐跳校验拖成无限循环。
     */
    private static final int MAX_REDIRECTS_LIMIT = 10;
    /**
     * 默认允许的远程主机。
     */
    private static final List<String> DEFAULT_ALLOWED_HOSTS = List.of(
            "github.com", "api.github.com", "codeload.github.com", "raw.githubusercontent.com");
    /**
     * 默认 GitHub API 地址。
     */
    private static final String DEFAULT_GITHUB_API_BASE_URL = "https://api.github.com";
    /**
     * 默认 User-Agent，GitHub 匿名接口要求携带。
     */
    private static final String DEFAULT_USER_AGENT = "dayixia-skill-importer/1.0";
    /**
     * 默认保留的文本资源后缀，与历史硬编码白名单一致。
     */
    private static final List<String> DEFAULT_TEXT_EXTENSIONS = List.of(
            "md", "markdown", "txt", "json", "yaml", "yml", "csv", "tsv", "xml");
    /**
     * 候选单页默认上限。
     */
    private static final int DEFAULT_MAX_CANDIDATES = 5;
    /**
     * 单次提交默认上限。
     */
    private static final int DEFAULT_MAX_BATCH_SIZE = 20;
    /**
     * 候选单页与提交数量的硬上限，配置超过即截断。
     */
    private static final int MAX_LIMIT = 50;

    public SkillImportProperties {
        maxPackageSize = positive(maxPackageSize, DEFAULT_MAX_PACKAGE_SIZE);
        maxExtractedSize = positive(maxExtractedSize, DEFAULT_MAX_EXTRACTED_SIZE);
        maxFileSize = positive(maxFileSize, DEFAULT_MAX_FILE_SIZE);
        maxContentSize = positive(maxContentSize, DEFAULT_MAX_CONTENT_SIZE);
        maxFiles = positive(maxFiles, DEFAULT_MAX_FILES);
        maxPathDepth = positive(maxPathDepth, DEFAULT_MAX_PATH_DEPTH);
        connectTimeout = positive(connectTimeout, DEFAULT_CONNECT_TIMEOUT);
        readTimeout = positive(readTimeout, DEFAULT_READ_TIMEOUT);
        maxRedirects = redirects(maxRedirects);
        allowedHosts = hosts(allowedHosts);
        allowLocalAddress = allowLocalAddress != null && allowLocalAddress;
        githubApiBaseUrl = githubApiBaseUrl(githubApiBaseUrl);
        githubToken = blank(githubToken) ? "" : githubToken.trim();
        userAgent = blank(userAgent) ? DEFAULT_USER_AGENT : userAgent.trim();
        textExtensions = extensions(textExtensions);
        maxCandidates = capped(maxCandidates, DEFAULT_MAX_CANDIDATES);
        maxBatchSize = capped(maxBatchSize, DEFAULT_MAX_BATCH_SIZE);
    }

    private static DataSize positive(DataSize value, DataSize fallback) {
        return value == null || value.toBytes() <= 0 ? fallback : value;
    }

    private static int positive(Integer value, int fallback) {
        return value == null || value <= 0 ? fallback : value;
    }

    private static Duration positive(Duration value, Duration fallback) {
        return value == null || value.isZero() || value.isNegative() ? fallback : value;
    }

    private static int redirects(Integer value) {
        if (value == null || value < 0) {
            return DEFAULT_MAX_REDIRECTS;
        }
        return Math.min(value, MAX_REDIRECTS_LIMIT);
    }

    /**
     * 数量上限：空值或非正数回落默认值，超过硬上限截断。
     */
    private static int capped(Integer value, int fallback) {
        if (value == null || value <= 0) {
            return fallback;
        }
        return Math.min(value, MAX_LIMIT);
    }

    private static List<String> hosts(List<String> hosts) {
        if (hosts == null || hosts.isEmpty()) {
            return DEFAULT_ALLOWED_HOSTS;
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String host : hosts) {
            if (host != null && !host.isBlank()) {
                normalized.add(host.trim().toLowerCase(Locale.ROOT));
            }
        }
        return normalized.isEmpty() ? DEFAULT_ALLOWED_HOSTS : List.copyOf(normalized);
    }

    /**
     * 后缀白名单：去点、去空白、统一小写、去重；空配置回落到默认值。
     */
    private static List<String> extensions(List<String> values) {
        if (values == null || values.isEmpty()) {
            return DEFAULT_TEXT_EXTENSIONS;
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String value : values) {
            if (value == null) {
                continue;
            }
            String extension = value.trim().toLowerCase(Locale.ROOT);
            if (extension.startsWith(".")) {
                extension = extension.substring(1);
            }
            if (!extension.isBlank()) {
                normalized.add(extension);
            }
        }
        return normalized.isEmpty() ? DEFAULT_TEXT_EXTENSIONS : List.copyOf(normalized);
    }

    private static String githubApiBaseUrl(String value) {
        if (blank(value)) {
            return DEFAULT_GITHUB_API_BASE_URL;
        }
        String trimmed = value.trim();
        if (!trimmed.startsWith("https://")) {
            throw new IllegalStateException("dayixia.ai.skill.import.github-api-base-url must use https");
        }
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    public ArchiveLimits archiveLimits() {
        return new ArchiveLimits(maxPackageSize.toBytes(), maxExtractedSize.toBytes(), maxFiles,
                maxFileSize.toBytes(), connectTimeout, readTimeout, readTimeout, maxRedirects,
                allowedHosts, allowLocalAddress, userAgent);
    }

    /**
     * 只列出排查需要的字段，并把 token 打码：record 默认实现会把敏感明文带进日志。
     */
    @Override
    public @NonNull String toString() {
        return "SkillImportProperties[githubApiBaseUrl=" + githubApiBaseUrl + ", githubToken="
                + (githubToken.isEmpty() ? "<empty>" : "***") + ", userAgent=" + userAgent + "]";
    }
}

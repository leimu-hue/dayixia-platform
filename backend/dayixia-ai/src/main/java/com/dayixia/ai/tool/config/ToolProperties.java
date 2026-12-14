package com.dayixia.ai.tool.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.time.Duration;

/**
 * 文件工具限制配置（dayixia.ai.tool.*）。
 *
 * <p>所有字段都有默认值，缺省或越界时回落到安全上限，不改变启动条件。
 *
 * @param maxFileSize    单次读写文件上限
 * @param maxReadLines   读取默认 / 最大行数
 * @param maxSearchFiles 单次搜索最多扫描文件数
 * @param maxResults     单次最多返回结果数
 * @param maxListDepth   列目录最大深度
 * @param regexMaxLength 正则模式最大长度
 * @param regexTimeout   单次 grep 扫描截止时间
 */
@ConfigurationProperties(prefix = "dayixia.ai.tool")
public record ToolProperties(
        DataSize maxFileSize,
        Integer maxReadLines,
        Integer maxSearchFiles,
        Integer maxResults,
        Integer maxListDepth,
        Integer regexMaxLength,
        Duration regexTimeout) {

    private static final DataSize DEFAULT_MAX_FILE_SIZE = DataSize.ofMegabytes(1);
    private static final int DEFAULT_MAX_READ_LINES = 400;
    private static final int DEFAULT_MAX_SEARCH_FILES = 2000;
    private static final int DEFAULT_MAX_RESULTS = 200;
    private static final int DEFAULT_MAX_LIST_DEPTH = 3;
    private static final int DEFAULT_REGEX_MAX_LENGTH = 200;
    private static final Duration DEFAULT_REGEX_TIMEOUT = Duration.ofMillis(200);

    public ToolProperties {
        maxFileSize = maxFileSize == null || maxFileSize.toBytes() <= 0 ? DEFAULT_MAX_FILE_SIZE : maxFileSize;
        maxReadLines = bound(maxReadLines, DEFAULT_MAX_READ_LINES, 2000);
        maxSearchFiles = bound(maxSearchFiles, DEFAULT_MAX_SEARCH_FILES, 10000);
        maxResults = bound(maxResults, DEFAULT_MAX_RESULTS, 1000);
        maxListDepth = bound(maxListDepth, DEFAULT_MAX_LIST_DEPTH, 5);
        regexMaxLength = bound(regexMaxLength, DEFAULT_REGEX_MAX_LENGTH, 500);
        regexTimeout = regexTimeout == null || regexTimeout.isNegative() || regexTimeout.isZero()
                ? DEFAULT_REGEX_TIMEOUT : min(regexTimeout, Duration.ofSeconds(2));
    }

    private static int bound(Integer value, int fallback, int max) {
        if (value == null || value <= 0) {
            return fallback;
        }
        return Math.min(value, max);
    }

    private static Duration min(Duration value, Duration max) {
        return value.compareTo(max) > 0 ? max : value;
    }

    /**
     * 单次读写文件上限（字节）。
     *
     * @return 上限字节数
     */
    public long maxFileSizeBytes() {
        return maxFileSize.toBytes();
    }
}

package com.dayixia.ai.tool.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 工具配置（dayixia.ai.tool.*）。
 *
 * <p>文件工具既有字段缺省或越界时回落到安全上限；每个内置工具必须独立配置超时范围，
 * 缺失任意工具配置时启动校验失败，不提供全局共享超时兜底项。
 *
 * @param maxFileSize    单次读写文件上限
 * @param maxReadLines   读取默认 / 最大行数
 * @param maxSearchFiles 单次搜索最多扫描文件数
 * @param maxResults     单次最多返回结果数
 * @param maxListDepth   列目录最大深度
 * @param regexMaxLength 正则模式最大长度
 * @param regexTimeout   单次 grep 扫描截止时间
 * @param timeouts       按工具名区分的超时配置
 */
@ConfigurationProperties(prefix = "dayixia.ai.tool")
public record ToolProperties(
        DataSize maxFileSize,
        Integer maxReadLines,
        Integer maxSearchFiles,
        Integer maxResults,
        Integer maxListDepth,
        Integer regexMaxLength,
        Duration regexTimeout,
        Map<String, ToolTimeout> timeouts) {

    /**
     * 需要独立超时配置的内置工具名。
     */
    public static final List<String> REQUIRED_TOOL_NAMES = List.of(
            "read_file", "write_file", "edit_file", "list_dir", "find_files", "grep", "skill", "skill_resource");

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
        timeouts = validateTimeouts(timeouts);
    }

    /**
     * 全部内置工具的默认超时配置，供测试与兼容构造使用。
     *
     * @return 默认超时配置
     */
    public static ToolProperties defaults() {
        return new ToolProperties(null, null, null, null, null, null, null, defaultTimeouts());
    }

    /**
     * 内置工具默认超时表。
     *
     * @return 默认超时映射
     */
    public static Map<String, ToolTimeout> defaultTimeouts() {
        Map<String, ToolTimeout> map = new LinkedHashMap<>();
        map.put("read_file", timeout(10_000, 100, 30_000));
        map.put("write_file", timeout(10_000, 100, 30_000));
        map.put("edit_file", timeout(10_000, 100, 30_000));
        map.put("list_dir", timeout(5_000, 100, 15_000));
        map.put("find_files", timeout(15_000, 100, 60_000));
        map.put("grep", timeout(15_000, 100, 60_000));
        map.put("skill", timeout(10_000, 100, 30_000));
        map.put("skill_resource", timeout(10_000, 100, 30_000));
        return Map.copyOf(map);
    }

    private static ToolTimeout timeout(long defaultMillis, long minMillis, long maxMillis) {
        return new ToolTimeout(Duration.ofMillis(defaultMillis), Duration.ofMillis(minMillis),
                Duration.ofMillis(maxMillis));
    }

    private static Map<String, ToolTimeout> validateTimeouts(Map<String, ToolTimeout> configured) {
        if (configured == null) {
            throw new IllegalStateException("Missing tool timeout configuration for: " + REQUIRED_TOOL_NAMES);
        }
        List<String> missing = REQUIRED_TOOL_NAMES.stream().filter(name -> configured.get(name) == null).toList();
        if (!missing.isEmpty()) {
            throw new IllegalStateException("Missing tool timeout configuration for: " + missing);
        }
        return Map.copyOf(configured);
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

    /**
     * 按工具名取独立超时配置；缺失时直接失败。
     *
     * @param toolName 工具名
     * @return 该工具超时配置
     */
    public ToolTimeout timeoutFor(String toolName) {
        ToolTimeout timeout = timeouts.get(toolName);
        if (timeout == null) {
            throw new IllegalStateException("Missing tool timeout configuration for: " + toolName);
        }
        return timeout;
    }
}

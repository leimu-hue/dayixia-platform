package com.dayixia.ai.skill.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.time.Duration;

/**
 * 技能导入暂存配置（dayixia.ai.skill.staging.*）。
 *
 * <p>暂存目录只存放来源包与待写入内容，与正式技能根目录隔离；{@code ttl} 既是批次有效期，
 * 也是已结束批次的索引保留期；{@code prepareTimeout} 单独回收上传中断留下的 {@code PREPARING}
 * 半批次，与 24 小时有效期分开配置。所有项越界一律回落默认值，不改变启动条件。
 *
 * @param root           暂存根目录
 * @param ttl            批次有效期
 * @param prepareTimeout {@code PREPARING} 半批次超时阈值
 * @param maxBatchBytes  单批暂存目录实际占用上限
 * @param maxTotalBytes  暂存根目录实际占用上限
 * @param cleanupEnabled 清理任务开关；关闭时只累计不回收
 */
@ConfigurationProperties(prefix = "dayixia.ai.skill.staging")
public record SkillStagingProperties(
        String root,
        Duration ttl,
        Duration prepareTimeout,
        DataSize maxBatchBytes,
        DataSize maxTotalBytes,
        Boolean cleanupEnabled) {

    /**
     * 默认暂存根目录。
     */
    public static final String DEFAULT_ROOT = "./data/skill-staging";
    /**
     * 默认有效期。
     */
    private static final Duration DEFAULT_TTL = Duration.ofHours(24);
    /**
     * 默认准备超时。
     */
    private static final Duration DEFAULT_PREPARE_TIMEOUT = Duration.ofMinutes(10);
    /**
     * 默认单批占用上限。
     */
    private static final DataSize DEFAULT_MAX_BATCH_BYTES = DataSize.ofMegabytes(200);
    /**
     * 默认暂存总量上限。
     */
    private static final DataSize DEFAULT_MAX_TOTAL_BYTES = DataSize.ofGigabytes(2);

    public SkillStagingProperties {
        root = root == null || root.isBlank() ? DEFAULT_ROOT : root.trim();
        ttl = positive(ttl, DEFAULT_TTL);
        prepareTimeout = positive(prepareTimeout, DEFAULT_PREPARE_TIMEOUT);
        maxBatchBytes = positive(maxBatchBytes, DEFAULT_MAX_BATCH_BYTES);
        maxTotalBytes = positive(maxTotalBytes, DEFAULT_MAX_TOTAL_BYTES);
        cleanupEnabled = cleanupEnabled == null || cleanupEnabled;
    }

    private static Duration positive(Duration value, Duration fallback) {
        return value == null || value.isZero() || value.isNegative() ? fallback : value;
    }

    private static DataSize positive(DataSize value, DataSize fallback) {
        return value == null || value.toBytes() <= 0 ? fallback : value;
    }
}

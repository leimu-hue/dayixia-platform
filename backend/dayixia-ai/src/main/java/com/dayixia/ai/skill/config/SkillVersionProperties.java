package com.dayixia.ai.skill.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 技能版本保留策略配置。
 *
 * @param retentionCount 当前版本之外保留的历史版本数，范围为 0 到 100，默认值为 5
 */
@ConfigurationProperties(prefix = "dayixia.ai.skill.version")
public record SkillVersionProperties(Integer retentionCount) {

    private static final int DEFAULT_RETENTION_COUNT = 5;
    private static final int MAX_RETENTION_COUNT = 100;

    public SkillVersionProperties {
        if (retentionCount == null || retentionCount < 0 || retentionCount > MAX_RETENTION_COUNT) {
            retentionCount = DEFAULT_RETENTION_COUNT;
        }
    }
}

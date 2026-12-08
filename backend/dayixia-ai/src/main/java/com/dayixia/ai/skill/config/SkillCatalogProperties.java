package com.dayixia.ai.skill.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 技能目录渲染配置（dayixia.ai.skill.catalog.*）。
 *
 * @param descriptionMaxLength 目录描述最大长度，最小 3，超过 1000 截断为 1000
 */
@ConfigurationProperties(prefix = "dayixia.ai.skill.catalog")
public record SkillCatalogProperties(Integer descriptionMaxLength) {

    /**
     * 目录描述默认最大长度。
     */
    private static final int DEFAULT_DESCRIPTION_MAX_LENGTH = 500;
    /**
     * 目录描述长度下限，低于该值没有可用语义。
     */
    private static final int MIN_DESCRIPTION_MAX_LENGTH = 3;
    /**
     * 目录描述长度硬上限，避免配置把目录撑爆上下文。
     */
    private static final int MAX_DESCRIPTION_MAX_LENGTH = 1000;

    public SkillCatalogProperties {
        if (descriptionMaxLength == null) {
            descriptionMaxLength = DEFAULT_DESCRIPTION_MAX_LENGTH;
        }
        descriptionMaxLength = Math.min(Math.max(descriptionMaxLength, MIN_DESCRIPTION_MAX_LENGTH),
                MAX_DESCRIPTION_MAX_LENGTH);
    }
}

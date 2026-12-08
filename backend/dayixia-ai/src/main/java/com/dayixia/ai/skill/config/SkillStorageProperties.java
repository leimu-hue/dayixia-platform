package com.dayixia.ai.skill.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 技能文件存储配置（dayixia.ai.skill.storage.*）。
 *
 * @param root 技能文件根目录；空白时回落默认值，绝对路径规范化与可写校验由本地存储实现完成
 */
@ConfigurationProperties(prefix = "dayixia.ai.skill.storage")
public record SkillStorageProperties(String root) {

    /**
     * 默认技能文件根目录。
     */
    public static final String DEFAULT_ROOT = "./data/skills";

    public SkillStorageProperties {
        if (root == null || root.isBlank()) {
            root = DEFAULT_ROOT;
        }
    }
}

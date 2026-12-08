package com.dayixia.user.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 头像本地存储配置（dayixia.storage.*）。
 */
@ConfigurationProperties(prefix = "dayixia.storage")
public record StorageProperties(String localRoot) {

    /**
     * 默认存储根目录。
     */
    public static final String DEFAULT_LOCAL_ROOT = "./data/files";

    public StorageProperties {
        if (localRoot == null || localRoot.isBlank()) {
            localRoot = DEFAULT_LOCAL_ROOT;
        }
    }
}

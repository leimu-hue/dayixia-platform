package com.dayixia.ai.agent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;

/**
 * 沙箱根目录配置（dayixia.ai.sandbox.*）。
 *
 * @param root 沙箱根目录，默认 {@code ./data/sandboxes}；支持相对路径与绝对路径
 */
@ConfigurationProperties(prefix = "dayixia.ai.sandbox")
public record AgentWorkspaceProperties(String root) {

    private static final String DEFAULT_ROOT = "./data/sandboxes";

    public AgentWorkspaceProperties {
        String configured = root == null || root.isBlank() ? DEFAULT_ROOT : root.trim();
        root = Path.of(configured).toAbsolutePath().normalize().toString();
    }
}

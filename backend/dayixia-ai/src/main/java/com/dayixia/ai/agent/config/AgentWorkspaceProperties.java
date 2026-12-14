package com.dayixia.ai.agent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;

/**
 * 会话工作区配置（dayixia.ai.agent.workspace.*）。
 *
 * @param root 工作区根目录，默认 {@code ./data/workspaces}；支持相对路径与绝对路径
 */
@ConfigurationProperties(prefix = "dayixia.ai.agent.workspace")
public record AgentWorkspaceProperties(String root) {

    private static final String DEFAULT_ROOT = "./data/workspaces";

    public AgentWorkspaceProperties {
        String configured = root == null || root.isBlank() ? DEFAULT_ROOT : root.trim();
        root = Path.of(configured).toAbsolutePath().normalize().toString();
    }
}

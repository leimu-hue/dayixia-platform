package com.dayixia.ai.agent.config;

import com.dayixia.ai.tool.workspace.WorkspaceResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 智能体工作区装配：把可配置根目录交给工具共享包的构造器。
 *
 * <p>{@code WorkspaceResolver} 本身不依赖智能体领域，测试可直接构造。
 */
@Configuration
public class AgentWorkspaceConfiguration {

    /**
     * 构造会话工作区解析器。
     *
     * @param properties 工作区配置
     * @return 工作区解析器
     */
    @Bean
    public WorkspaceResolver workspaceResolver(AgentWorkspaceProperties properties) {
        return new WorkspaceResolver(properties.root());
    }
}

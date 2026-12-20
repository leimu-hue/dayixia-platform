package com.dayixia.ai.agent.config;

import com.dayixia.ai.tool.sandbox.SandboxResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 项目沙箱装配：把可配置根目录交给沙箱解析器。
 *
 * <p>{@code SandboxResolver} 本身不依赖智能体领域，测试可直接构造。
 */
@Configuration
public class AgentWorkspaceConfiguration {

    /**
     * 构造项目沙箱解析器。
     *
     * @param properties 沙箱配置
     * @return 沙箱解析器
     */
    @Bean
    public SandboxResolver sandboxResolver(AgentWorkspaceProperties properties) {
        return new SandboxResolver(properties.root());
    }
}

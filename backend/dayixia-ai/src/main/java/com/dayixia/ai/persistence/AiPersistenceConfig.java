package com.dayixia.ai.persistence;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

/**
 * AI 模块持久层装配。
 *
 * <p>启动类不在 com.dayixia.ai 包下，需显式声明 Mapper 扫描；
 * MyBatis-Plus 分页拦截器与审计填充器由全局配置统一注册，这里不重复声明，避免 Bean 冲突。
 */
@Configuration
@MapperScan({"com.dayixia.ai.modelconfig.mapper", "com.dayixia.ai.skill.mapper",
        "com.dayixia.ai.skill.staging.mapper", "com.dayixia.ai.channel.mapper",
        "com.dayixia.ai.agent.mapper", "com.dayixia.ai.workspace.mapper"})
public class AiPersistenceConfig {
}

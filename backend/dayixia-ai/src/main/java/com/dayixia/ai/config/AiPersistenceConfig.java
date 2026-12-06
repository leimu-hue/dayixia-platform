package com.dayixia.ai.config;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

/**
 * AI 模块持久层装配。
 *
 * <p>启动类不在 com.dayixia.ai 包下，需显式声明 Mapper 扫描；
 * MyBatis-Plus 分页拦截器与审计填充器已由用户模块全局注册，这里不重复声明，避免 Bean 冲突。
 */
@Configuration
@MapperScan("com.dayixia.ai.modelconfig.mapper")
public class AiPersistenceConfig {
}

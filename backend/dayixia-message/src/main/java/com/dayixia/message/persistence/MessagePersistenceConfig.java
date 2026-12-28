package com.dayixia.message.persistence;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

/**
 * 消息模块持久层装配。
 *
 * <p>启动类不在本模块包下，需显式声明 Mapper 扫描；分页拦截器与审计填充器由全局配置统一注册。
 */
@Configuration
@MapperScan("com.dayixia.message.mapper")
public class MessagePersistenceConfig {
}

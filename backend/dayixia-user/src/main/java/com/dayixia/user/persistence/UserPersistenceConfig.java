package com.dayixia.user.persistence;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

/**
 * 用户模块持久层装配。
 *
 * <p>启动类不在 com.dayixia.user 包下，自动扫描覆盖不到，需显式声明；
 * 分页拦截器是全平台能力，由服务入口模块统一注册，这里不重复声明，避免 Bean 冲突。
 */
@Configuration
@MapperScan("com.dayixia.user.mapper")
public class UserPersistenceConfig {
}

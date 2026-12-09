package com.dayixia.server.config;

import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.dayixia.server.enums.DbDialect;
import com.dayixia.server.interceptor.LikeEscapeInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 全局持久层配置。
 *
 * <p>分页插件是分页查询（Page / IPage）生效的前提，缺失时查询不会带 LIMIT；
 * 它属于全平台能力，统一在服务入口模块注册，业务模块只声明各自的 Mapper 扫描。
 *
 * <p>分页方言由 {@link DbDialect} 显式指定：不使用无参构造的自动探测，避免代理驱动或
 * 连接池启动期探测出错时静默走错方言。
 *
 * <p>{@link LikeEscapeInterceptor} 同样以 Bean 注册：MyBatis-Plus 启动器会把容器里的
 * {@code org.apache.ibatis.plugin.Interceptor} 全部挂到 SqlSessionFactory。
 */
@Configuration
public class MybatisPlusConfig {

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor(DbDialect dialect) {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(dialect.getPaginationDbType()));
        return interceptor;
    }

    @Bean
    public LikeEscapeInterceptor likeEscapeInterceptor() {
        return new LikeEscapeInterceptor();
    }
}

package com.dayixia.server.config;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.dayixia.server.interceptor.LikeEscapeInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 全局持久层配置。
 *
 * <p>分页插件是分页查询（Page / IPage）生效的前提，缺失时查询不会带 LIMIT；
 * 它属于全平台能力，统一在服务入口模块注册，业务模块只声明各自的 Mapper 扫描。
 *
 * <p>{@link LikeEscapeInterceptor} 同样以 Bean 注册：MyBatis-Plus 启动器会把容器里的
 * {@code org.apache.ibatis.plugin.Interceptor} 全部挂到 SqlSessionFactory。
 */
@Configuration
public class MybatisPlusConfig {

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
        return interceptor;
    }

    @Bean
    public LikeEscapeInterceptor likeEscapeInterceptor() {
        return new LikeEscapeInterceptor();
    }
}

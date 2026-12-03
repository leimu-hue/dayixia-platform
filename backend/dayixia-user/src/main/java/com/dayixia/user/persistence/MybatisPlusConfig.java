package com.dayixia.user.persistence;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;

/**
 * MyBatis-Plus 持久层配置。
 *
 * <p>Mapper 接口扫描：启动类不在 com.dayixia.user 包下，自动扫描覆盖不到，需显式声明；
 * 分页插件是分页查询（Page / IPage）生效的前提，缺失时查询不会带 LIMIT。
 */
@Configuration
@MapperScan("com.dayixia.user.mapper")
public class MybatisPlusConfig {

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.MYSQL));
        return interceptor;
    }
}

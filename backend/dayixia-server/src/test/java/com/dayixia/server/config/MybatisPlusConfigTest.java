package com.dayixia.server.config;

import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.dayixia.server.enums.DbDialect;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 全局持久层配置测试：分页拦截器必须有且只有一个，并绑定显式配置的方言。
 *
 * <p>两种方言都要断言：只用 MySQL 断言无法暴露「改回自动探测」或「方言取错」的回归。
 */
class MybatisPlusConfigTest {

    @ParameterizedTest
    @EnumSource(DbDialect.class)
    void registersSinglePaginationInterceptorOfConfiguredDialect(DbDialect dialect) {
        MybatisPlusInterceptor interceptor = new MybatisPlusConfig().mybatisPlusInterceptor(dialect);

        assertThat(interceptor.getInterceptors())
                .singleElement()
                .isInstanceOfSatisfying(PaginationInnerInterceptor.class,
                        pagination -> assertThat(pagination.getDbType()).isEqualTo(dialect.getPaginationDbType()));
    }

    @Test
    void keepsLikeEscapeInterceptor() {
        assertThat(new MybatisPlusConfig().likeEscapeInterceptor()).isNotNull();
    }
}

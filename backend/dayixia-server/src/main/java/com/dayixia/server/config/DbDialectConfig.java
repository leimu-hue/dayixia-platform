package com.dayixia.server.config;

import com.dayixia.server.enums.DbDialect;
import org.springframework.boot.flyway.autoconfigure.FlywayConfigurationCustomizer;
import org.springframework.boot.jdbc.DatabaseDriver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/**
 * 方言装配：读取配置、做启动一致性校验，并派生迁移脚本目录。
 *
 * <p>校验对象是 Environment 中配置的 {@code spring.datasource.url} 的数据库种类，不是实际
 * DataSource 的连接地址：集成测试的 MySQL 分支由服务连接细节覆盖实际连接，但不写回 Environment，
 * 配置属性仍为 MySQL 地址，方言自洽。校验失败一律拒绝启动，不做自动纠正。
 */
@Configuration(proxyBeanMethods = false)
public class DbDialectConfig {

    /**
     * 方言配置项。
     */
    static final String DIALECT_PROPERTY = "dayixia.db.dialect";

    /**
     * 连接地址配置项。
     */
    static final String DATASOURCE_URL_PROPERTY = "spring.datasource.url";

    /**
     * 未配置方言时的默认值：MySQL 保持默认与存量部署零改动。
     */
    private static final String DEFAULT_DIALECT = "mysql";

    /**
     * 声明方言 Bean：解析配置值，并校验与连接地址推断结果一致。
     *
     * @param environment 运行环境
     * @return 校验通过的方言
     * @throws IllegalStateException    连接地址推断结果与配置不一致，或缺少连接地址
     * @throws IllegalArgumentException 方言取值非法
     */
    @Bean
    public DbDialect dbDialect(Environment environment) {
        DbDialect dialect = DbDialect.from(environment.getProperty(DIALECT_PROPERTY, DEFAULT_DIALECT));
        String url = environment.getRequiredProperty(DATASOURCE_URL_PROPERTY);
        DatabaseDriver actual = DatabaseDriver.fromJdbcUrl(url);
        if (actual != dialect.getExpectedDriver()) {
            // 消息只含配置值与推断结果：连接地址可能带凭据片段，不打印
            throw new IllegalStateException("Database dialect mismatch: " + DIALECT_PROPERTY + "=" + dialect.getCode()
                    + " but " + DATASOURCE_URL_PROPERTY + " points to " + actual.getId()
                    + "; set both to the same database");
        }
        return dialect;
    }

    /**
     * 启动期迁移目录：由方言派生，框架在应用完配置属性后回调，因此覆盖配置文件中的取值。
     *
     * @param dialect 已校验的方言
     * @return 迁移目录自定义器
     */
    @Bean
    public FlywayConfigurationCustomizer flywayDialectCustomizer(DbDialect dialect) {
        return configuration -> configuration.locations(dialect.getMigrationLocation());
    }
}

package com.dayixia.server.config;

import com.dayixia.server.enums.DbDialect;
import com.dayixia.server.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.DatabaseDriver;
import org.springframework.core.env.Environment;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 方言选择在真实上下文中的落地结果。
 *
 * <p>覆盖两条实施前 POC：方言与配置地址一致；SQLite 分支跳过容器 Bean 后连接细节不残留覆盖，
 * 数据源确实连到文件库并使用独立脚本目录。MySQL 分支由容器连接细节提供实际连接，
 * 配置属性仍为 MySQL 地址，因此同一套断言在两个方言下都成立。
 */
class DialectSelectionIT extends IntegrationTestBase {

    @Autowired
    private DbDialect dialect;

    @Autowired
    private Environment environment;

    @Autowired
    private DataSource dataSource;

    @Test
    void configuredDialectMatchesDatasourceUrl() {
        String url = environment.getProperty("spring.datasource.url");

        assertThat(DatabaseDriver.fromJdbcUrl(url)).isEqualTo(dialect.getExpectedDriver());
    }

    @Test
    void datasourceConnectsToConfiguredDialect() throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            assertThat(connection.getMetaData().getURL()).startsWith("jdbc:" + dialect.getCode() + ":");
        }
    }

}

package com.dayixia.server.config;

import com.dayixia.server.enums.DbDialect;
import com.dayixia.server.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.DatabaseDriver;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.testcontainers.mysql.MySQLContainer;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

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
    private ApplicationContext context;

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

    @Test
    void sqliteBranchSkipsContainerAndUsesOwnScripts() {
        assumeTrue(dialect == DbDialect.SQLITE, "仅 SQLite 分支断言容器与脚本目录");

        assertThat(context.getBeanNamesForType(MySQLContainer.class)).isEmpty();
        // 部分唯一索引只存在于 SQLite 脚本：存在即证明启动期迁移走的是独立目录
        Integer partialIndex = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sqlite_master WHERE type = 'index' AND name = 'uk_ai_skill_active_name'",
                Integer.class);
        assertThat(partialIndex).isEqualTo(1);
    }
}

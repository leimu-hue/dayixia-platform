package com.dayixia.server.config;

import com.dayixia.server.enums.DbDialect;
import org.springframework.boot.flyway.autoconfigure.FlywayConfigurationCustomizer;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.boot.jdbc.DatabaseDriver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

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
     * SQLite 连接地址前缀：地址中此后到查询串之前的部分即数据库文件路径。
     */
    private static final String SQLITE_URL_PREFIX = "jdbc:sqlite:";

    /**
     * 内存库与 URI 形式的连接目标前缀：由驱动自行处理，没有可建的上级目录。
     */
    private static final String[] NON_FILE_TARGET_PREFIXES = {":memory:", "file:"};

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

    /**
     * 迁移前补齐 SQLite 数据库文件所在目录。
     *
     * <p>SQLite 驱动会按连接地址创建数据库文件，但不会创建上级目录，目录缺失时首次连接即报
     * {@code SQLITE_CANTOPEN}；容器部署由镜像预建数据卷挂载点，本地开发没有这一步，故在此补齐。
     * MySQL 分支不做任何文件系统操作，保持原有迁移行为。
     *
     * @param dialect     已校验的方言
     * @param environment 运行环境，用于读取连接地址
     * @return 迁移策略
     */
    @Bean
    public FlywayMigrationStrategy flywayMigrationStrategy(DbDialect dialect, Environment environment) {
        return flyway -> {
            if (dialect == DbDialect.SQLITE) {
                createSqliteParentDirectory(environment.getRequiredProperty(DATASOURCE_URL_PROPERTY));
            }
            flyway.migrate();
        };
    }

    /**
     * 按连接地址创建 SQLite 数据库文件的上级目录；目录已存在时视为成功。
     *
     * @param url 连接地址，已由方言校验确认指向 SQLite
     * @throws UncheckedIOException 目录创建失败
     */
    private static void createSqliteParentDirectory(String url) {
        String path = url.substring(SQLITE_URL_PREFIX.length());
        int queryStart = path.indexOf('?');
        if (queryStart >= 0) {
            path = path.substring(0, queryStart);
        }
        if (path.isBlank()) {
            return;
        }
        for (String prefix : NON_FILE_TARGET_PREFIXES) {
            if (path.startsWith(prefix)) {
                return;
            }
        }
        Path parent = Path.of(path).toAbsolutePath().getParent();
        if (parent == null) {
            return;
        }
        try {
            Files.createDirectories(parent);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to create SQLite database directory: " + parent, e);
        }
    }
}

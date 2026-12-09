package com.dayixia.server.config;

import com.dayixia.server.enums.DbDialect;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.Location;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.jdbc.DatabaseDriver;
import org.springframework.mock.env.MockEnvironment;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * 方言解析、派生与启动一致性校验。
 *
 * <p>校验口径：读取的是 Environment 中 {@code spring.datasource.url} 的数据库种类，
 * 不是实际 DataSource 的连接地址；集成测试的 MySQL 分支由服务连接细节覆盖实际连接但不写回 Environment。
 */
class DbDialectConfigTest {

    private static final String DIALECT_PROPERTY = "dayixia.db.dialect";
    private static final String URL_PROPERTY = "spring.datasource.url";
    private static final String MYSQL_URL = "jdbc:mysql://localhost:3306/dayixia?useSSL=false";
    private static final String SQLITE_URL = "jdbc:sqlite:target/it-dayixia.db?busy_timeout=5000";

    private final DbDialectConfig config = new DbDialectConfig();

    @ParameterizedTest
    @CsvSource({"mysql, MYSQL", "MySQL, MYSQL", "'  MySQL  ', MYSQL", "sqlite, SQLITE", "SQLITE, SQLITE"})
    void parsesConfiguredValueCaseInsensitively(String value, DbDialect expected) {
        assertThat(DbDialect.from(value)).isEqualTo(expected);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "postgres", "oracle"})
    void rejectsBlankOrUnsupportedValue(String value) {
        assertThatThrownBy(() -> DbDialect.from(value))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("mysql")
                .hasMessageContaining("sqlite");
    }

    @Test
    void derivesDialectSpecificArtifacts() {
        assertThat(DbDialect.MYSQL.getPaginationDbType().getDb()).isEqualTo("mysql");
        assertThat(DbDialect.SQLITE.getPaginationDbType().getDb()).isEqualTo("sqlite");
        assertThat(DbDialect.MYSQL.getMigrationLocation()).isEqualTo("classpath:db/migration");
        assertThat(DbDialect.SQLITE.getMigrationLocation()).isEqualTo("classpath:db/migration-sqlite");
        assertThat(DbDialect.MYSQL.getExpectedDriver()).isEqualTo(DatabaseDriver.MYSQL);
        assertThat(DbDialect.SQLITE.getExpectedDriver()).isEqualTo(DatabaseDriver.SQLITE);
    }

    @Test
    void acceptsConsistentMysqlConfiguration() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty(DIALECT_PROPERTY, "mysql")
                .withProperty(URL_PROPERTY, MYSQL_URL);

        assertThat(config.dbDialect(environment)).isEqualTo(DbDialect.MYSQL);
    }

    @Test
    void acceptsConsistentSqliteConfiguration() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty(DIALECT_PROPERTY, "sqlite")
                .withProperty(URL_PROPERTY, SQLITE_URL);

        assertThat(config.dbDialect(environment)).isEqualTo(DbDialect.SQLITE);
    }

    @Test
    void fallsBackToMysqlWhenDialectIsAbsent() {
        MockEnvironment environment = new MockEnvironment().withProperty(URL_PROPERTY, MYSQL_URL);

        assertThat(config.dbDialect(environment)).isEqualTo(DbDialect.MYSQL);
    }

    @Test
    void rejectsSqliteDialectWithMysqlUrl() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty(DIALECT_PROPERTY, "sqlite")
                .withProperty(URL_PROPERTY, MYSQL_URL);

        assertThatThrownBy(() -> config.dbDialect(environment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("sqlite")
                .hasMessageContaining("mysql");
    }

    @Test
    void rejectsMysqlDialectWithSqliteUrl() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty(DIALECT_PROPERTY, "mysql")
                .withProperty(URL_PROPERTY, SQLITE_URL);

        assertThatThrownBy(() -> config.dbDialect(environment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("mysql")
                .hasMessageContaining("sqlite");
    }

    @Test
    void rejectsUnrecognizedProtocol() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty(DIALECT_PROPERTY, "mysql")
                .withProperty(URL_PROPERTY, "jdbc:unknowndb://localhost:1234/dayixia");

        assertThatThrownBy(() -> config.dbDialect(environment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("unknown");
    }

    @Test
    void rejectsMissingDatasourceUrl() {
        MockEnvironment environment = new MockEnvironment().withProperty(DIALECT_PROPERTY, "mysql");

        assertThatThrownBy(() -> config.dbDialect(environment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(URL_PROPERTY);
    }

    @Test
    void mismatchMessageDoesNotLeakCredentials() {
        String urlWithCredential = "jdbc:mysql://localhost:3306/dayixia?password=top-secret-value";
        MockEnvironment environment = new MockEnvironment()
                .withProperty(DIALECT_PROPERTY, "sqlite")
                .withProperty(URL_PROPERTY, urlWithCredential);

        assertThatThrownBy(() -> config.dbDialect(environment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("top-secret-value")
                .hasMessageNotContaining("jdbc:mysql");
    }

    @ParameterizedTest
    @EnumSource(DbDialect.class)
    void customizerOverridesConfiguredLocations(DbDialect dialect) {
        FluentConfiguration configuration = new FluentConfiguration(getClass().getClassLoader());
        configuration.locations("classpath:db/migration");

        config.flywayDialectCustomizer(dialect).customize(configuration);

        assertThat(configuration.getLocations())
                .extracting(Location::getDescriptor)
                .containsExactly(dialect.getMigrationLocation());
    }

    @Test
    void createsMissingSqliteDirectoryBeforeMigration(@TempDir Path tempDir) {
        Path dbFile = tempDir.resolve("data/db/dayixia.db");
        MockEnvironment environment = sqliteEnvironment(dbFile);
        Flyway flyway = mock(Flyway.class);

        config.flywayMigrationStrategy(config.dbDialect(environment), environment).migrate(flyway);

        assertThat(dbFile.getParent()).isDirectory();
        verify(flyway).migrate();
    }

    @Test
    void toleratesMemoryDatabaseWithoutDirectory(@TempDir Path tempDir) {
        MockEnvironment environment = new MockEnvironment()
                .withProperty(DIALECT_PROPERTY, "sqlite")
                .withProperty(URL_PROPERTY, "jdbc:sqlite::memory:");
        Flyway flyway = mock(Flyway.class);

        config.flywayMigrationStrategy(config.dbDialect(environment), environment).migrate(flyway);

        verify(flyway).migrate();
    }

    @Test
    void runsPlainMigrationForMysql() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty(DIALECT_PROPERTY, "mysql")
                .withProperty(URL_PROPERTY, MYSQL_URL);
        Flyway flyway = mock(Flyway.class);

        config.flywayMigrationStrategy(config.dbDialect(environment), environment).migrate(flyway);

        verify(flyway).migrate();
    }

    /**
     * 构造指向临时目录的 SQLite 环境：地址用正斜杠拼接，与配置文件中的写法一致。
     */
    private static MockEnvironment sqliteEnvironment(Path dbFile) {
        String path = dbFile.toAbsolutePath().toString().replace('\\', '/');
        return new MockEnvironment()
                .withProperty(DIALECT_PROPERTY, "sqlite")
                .withProperty(URL_PROPERTY, "jdbc:sqlite:" + path + "?busy_timeout=5000&journal_mode=WAL");
    }
}

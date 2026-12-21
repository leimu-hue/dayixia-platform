package com.dayixia.server.support;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import javax.sql.DataSource;
import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 集成测试清理脚本门禁：新迁移表必须进入清理清单，清理后业务数据与固定种子符合约定。
 */
class CleanupCoverageIT extends IntegrationTestBase {

    private static final Pattern CREATE_TABLE = Pattern.compile(
            "(?i)CREATE\\s+TABLE(?:\\s+IF\\s+NOT\\s+EXISTS)?\\s+[`\"]?([a-zA-Z0-9_]+)[`\"]?");
    private static final Pattern DELETE_FROM = Pattern.compile(
            "(?i)DELETE\\s+FROM\\s+[`\"]?([a-zA-Z0-9_]+)[`\"]?");

    @Autowired
    private DataSource dataSource;

    @Test
    void cleanupScriptCoversEveryMigratedBusinessTable() throws IOException, URISyntaxException {
        Set<String> migratedTables = migratedTables();
        Set<String> cleanedTables = cleanedTables();

        assertThat(migratedTables).isNotEmpty();
        assertThat(cleanedTables)
                .as("新增迁移表必须追加到 sql/cleanup.sql 的 DELETE FROM 清单")
                .containsAll(migratedTables);
    }

    @Test
    void cleanupRemovesBusinessDataButKeepsHistoryAndSeedAccounts() throws SQLException, IOException {
        int historyBefore = count("flyway_schema_history");
        String tempUsername = uniqueName("cleanup_user_");
        jdbcTemplate.update(
                "INSERT INTO sys_user (username, email) VALUES (?, ?)",
                tempUsername,
                emailOf(tempUsername));

        try (Connection connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("sql/cleanup.sql"));
        }

        assertThat(countWhere("sys_user", "username = '" + tempUsername + "'")).isZero();
        assertThat(countWhere("sys_user", "username = 'admin01'")).isEqualTo(1);
        assertThat(countWhere("ai_channel_account", "account_key = 'platform-default'")).isEqualTo(1);
        assertThat(count("flyway_schema_history")).isEqualTo(historyBefore);

        for (String table : cleanedTables()) {
            if (!table.equals("sys_user") && !table.equals("ai_channel_account")) {
                assertThat(count(table)).as("清理后业务表应为空：%s", table).isZero();
            }
        }
        assertThat(count("sys_user")).isEqualTo(1);
        assertThat(count("ai_channel_account")).isEqualTo(1);
    }

    private int count(String table) {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
        return count == null ? 0 : count;
    }

    private int countWhere(String table, String condition) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE " + condition,
                Integer.class);
        return count == null ? 0 : count;
    }

    private Set<String> migratedTables() throws IOException, URISyntaxException {
        URL resource = getClass().getClassLoader().getResource("db/migration");
        assertThat(resource).as("MySQL 迁移脚本目录缺失").isNotNull();
        Path directory = Paths.get(resource.toURI());
        Set<String> tables = new TreeSet<>();
        try (Stream<Path> files = Files.list(directory)) {
            for (Path file : files.filter(path -> path.getFileName().toString().matches("V\\d+__[\\w-]+\\.sql"))
                    .toList()) {
                String sql = Files.readString(file);
                Matcher matcher = CREATE_TABLE.matcher(sql);
                while (matcher.find()) {
                    tables.add(matcher.group(1).toLowerCase());
                }
            }
        }
        return tables;
    }

    private Set<String> cleanedTables() throws IOException {
        String sql = new ClassPathResource("sql/cleanup.sql").getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        Matcher matcher = DELETE_FROM.matcher(sql);
        Set<String> tables = new TreeSet<>();
        while (matcher.find()) {
            tables.add(matcher.group(1).toLowerCase());
        }
        return tables;
    }
}

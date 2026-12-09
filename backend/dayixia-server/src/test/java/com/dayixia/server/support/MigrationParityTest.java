package com.dayixia.server.support;

import com.dayixia.server.enums.DbDialect;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 迁移脚本目录一致性：两套版本脚本的版本集合必须逐一对齐。
 *
 * <p>双份脚本是本方案的主要长期成本，新增结构变更必须同批新增两套；本用例把该约束变成可执行门禁，
 * 缺失或多出版本都在构建期暴露，而不是等到某个方言启动迁移才失败。
 */
class MigrationParityTest {

    private static final Pattern SCRIPT_NAME = Pattern.compile("^V(\\d+)__[\\w-]+\\.sql$");

    @Test
    void sqliteScriptsCoverSameVersionsAsMysql() throws IOException, URISyntaxException {
        Set<String> mysqlVersions = versionsOf("db/migration");
        Set<String> sqliteVersions = versionsOf("db/migration-sqlite");

        assertThat(mysqlVersions).isNotEmpty();
        assertThat(sqliteVersions).isEqualTo(mysqlVersions);
    }

    @Test
    void sqliteDirectoryIsNotNestedUnderFrozenMysqlDirectory() {
        String mysqlLocation = DbDialect.MYSQL.getMigrationLocation();
        String sqliteLocation = DbDialect.SQLITE.getMigrationLocation();

        assertThat(sqliteLocation).isNotEqualTo(mysqlLocation);
        // 递归扫描会把 SQLite 的 V1 与 MySQL 的 V1 撞版本，并污染存量库校验和
        assertThat(sqliteLocation).doesNotStartWith(mysqlLocation + "/");
    }

    private Set<String> versionsOf(String directory) throws IOException, URISyntaxException {
        URL resource = getClass().getClassLoader().getResource(directory);
        assertThat(resource).as("迁移脚本目录缺失：%s", directory).isNotNull();
        Path path = Paths.get(resource.toURI());
        try (Stream<Path> files = Files.list(path)) {
            return files.map(file -> file.getFileName().toString())
                    .map(SCRIPT_NAME::matcher)
                    .filter(Matcher::matches)
                    .map(matcher -> matcher.group(1))
                    .collect(Collectors.toCollection(TreeSet::new));
        }
    }
}

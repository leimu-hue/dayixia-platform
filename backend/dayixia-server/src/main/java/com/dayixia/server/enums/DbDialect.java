package com.dayixia.server.enums;

import com.baomidou.mybatisplus.annotation.DbType;
import lombok.Getter;
import org.springframework.boot.jdbc.DatabaseDriver;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * 数据库方言：运行时差异的唯一事实来源。
 *
 * <p>分页方言、迁移脚本目录、连接地址应有的数据库种类全部由本枚举派生，业务代码不按库分支；
 * 连接池上限不由方言派生，由部署方按目标库通过环境变量注入。
 *
 * <p>取值来自配置 {@code dayixia.db.dialect}（默认 {@code mysql}）。默认值在配置层给出，
 * 枚举本身不内置回落：非法或空值一律拒绝启动，避免配置漂移后静默走错方言。
 */
@Getter
public enum DbDialect {

    /**
     * MySQL：默认方言与回归基线，迁移脚本目录为冻结的 {@code db/migration}。
     */
    MYSQL("mysql", DbType.MYSQL, "classpath:db/migration", DatabaseDriver.MYSQL),

    /**
     * SQLite：单机文件库，迁移脚本为独立目录的等价脚本。
     */
    SQLITE("sqlite", DbType.SQLITE, "classpath:db/migration-sqlite", DatabaseDriver.SQLITE);

    /**
     * 配置取值，用于配置声明与错误消息。
     */
    private final String code;

    /**
     * 分页插件方言：显式指定，不使用无参自动探测。
     */
    private final DbType paginationDbType;

    /**
     * 启动期版本脚本目录：两个方言各用独立目录，避免递归扫描撞版本号。
     */
    private final String migrationLocation;

    /**
     * 连接地址应推断出的数据库种类，用于启动一致性校验。
     */
    private final DatabaseDriver expectedDriver;

    DbDialect(String code, DbType paginationDbType, String migrationLocation, DatabaseDriver expectedDriver) {
        this.code = code;
        this.paginationDbType = paginationDbType;
        this.migrationLocation = migrationLocation;
        this.expectedDriver = expectedDriver;
    }

    /**
     * 解析配置值：大小写不敏感，允许首尾空白。
     *
     * @param value 配置值
     * @return 方言实例
     * @throws IllegalArgumentException 值为空或不在允许集合内
     */
    public static DbDialect from(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    "Database dialect must not be blank; allowed values: " + allowedCodes());
        }
        String trimmed = value.trim();
        String key = trimmed.toLowerCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(dialect -> dialect.code.equals(key))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unsupported database dialect: '" + trimmed + "'; allowed values: " + allowedCodes()));
    }

    private static String allowedCodes() {
        return Arrays.stream(values()).map(DbDialect::getCode).collect(Collectors.joining(", "));
    }
}

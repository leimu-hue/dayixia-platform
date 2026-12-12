package com.dayixia.server.config;

import org.jspecify.annotations.NonNull;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.support.SQLExceptionTranslator;

import java.sql.SQLException;

/**
 * SQLite 唯一约束冲突翻译器：把唯一冲突映射为 {@link DuplicateKeyException}。
 *
 * <p>SQLite 用同一个错误码 19 表达全部约束冲突（UNIQUE / NOT NULL / FOREIGN KEY / CHECK），
 * 只看错误码会把非唯一冲突误判成业务冲突，因此必须结合消息判断：只有消息含
 * {@code UNIQUE constraint failed} 才翻译，其余返回 {@code null} 交由框架内置翻译链继续处理。
 *
 * <p>注册方式见 classpath 根 {@code sql-error-codes.xml}：仅对产品名 {@code SQLite} 生效，
 * MySQL 等其余方言沿用框架内置错误码表。
 */
public class SqliteUniqueConstraintTranslator implements SQLExceptionTranslator {

    /**
     * SQLite 约束冲突错误码（SQLITE_CONSTRAINT）。
     */
    private static final int CONSTRAINT_VIOLATION = 19;

    /**
     * 唯一约束冲突消息前缀，由 SQLite 引擎输出。
     */
    private static final String UNIQUE_VIOLATION = "UNIQUE constraint failed";

    /**
     * 翻译异常。
     *
     * @param task 任务描述，可为空
     * @param sql  出错的 SQL，可为空
     * @param ex   原始异常
     * @return 唯一冲突对应的异常；非唯一冲突返回 {@code null}，由默认链继续翻译
     */
    @Override
    public DataAccessException translate(@NonNull String task, String sql, SQLException ex) {
        if (ex.getErrorCode() != CONSTRAINT_VIOLATION) {
            return null;
        }
        String message = ex.getMessage();
        if (message == null || !message.contains(UNIQUE_VIOLATION)) {
            return null;
        }
        return new DuplicateKeyException(task + ": " + message, ex);
    }
}

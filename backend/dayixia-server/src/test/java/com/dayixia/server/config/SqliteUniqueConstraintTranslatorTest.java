package com.dayixia.server.config;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * SQLite 唯一冲突翻译：只翻译唯一约束，其余约束与错误码返回空走框架默认链。
 *
 * <p>SQLite 用同一错误码 19 表达 UNIQUE / NOT NULL / FOREIGN KEY / CHECK，
 * 只看错误码会把非唯一冲突误判成业务冲突，因此消息判断是必需分支。
 */
class SqliteUniqueConstraintTranslatorTest {

    private static final int CONSTRAINT_VIOLATION = 19;
    private static final String UNIQUE_MESSAGE =
            "[SQLITE_CONSTRAINT_UNIQUE] A UNIQUE constraint failed (UNIQUE constraint failed: sys_user.username)";

    private final SqliteUniqueConstraintTranslator translator = new SqliteUniqueConstraintTranslator();

    @Test
    void translatesUniqueConstraintViolation() {
        SQLException cause = new SQLException(UNIQUE_MESSAGE, "23000", CONSTRAINT_VIOLATION);

        assertThat(translator.translate("Insert user", "insert into sys_user ...", cause))
                .isInstanceOfSatisfying(DuplicateKeyException.class, translated -> {
                    assertThat(translated.getCause()).isSameAs(cause);
                    assertThat(translated.getMessage()).contains("Insert user").contains("UNIQUE constraint failed");
                });
    }

    @Test
    void ignoresNotNullConstraint() {
        SQLException cause = new SQLException(
                "[SQLITE_CONSTRAINT_NOTNULL] A NOT NULL constraint failed (NOT NULL constraint failed: sys_user.username)",
                "23000", CONSTRAINT_VIOLATION);

        assertThat(translator.translate("Insert user", "insert into sys_user ...", cause)).isNull();
    }

    @Test
    void ignoresForeignKeyConstraint() {
        SQLException cause = new SQLException(
                "[SQLITE_CONSTRAINT_FOREIGNKEY] A foreign key constraint failed", "23000", CONSTRAINT_VIOLATION);

        assertThat(translator.translate("Delete channel", "delete from ai_channel ...", cause)).isNull();
    }

    @Test
    void ignoresOtherErrorCodes() {
        SQLException cause = new SQLException("UNIQUE constraint failed: sys_user.username", "HY000", 1);

        assertThat(translator.translate("Insert user", "insert into sys_user ...", cause)).isNull();
    }

    @Test
    void ignoresNullMessageWithoutFailing() {
        SQLException cause = new SQLException(null, "23000", CONSTRAINT_VIOLATION);

        assertThat(translator.translate("Insert user", "insert into sys_user ...", cause)).isNull();
    }
}

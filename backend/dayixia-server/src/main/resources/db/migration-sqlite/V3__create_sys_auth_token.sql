-- 令牌治理（版本 3，SQLite 方言）：登录刷新令牌表
-- 与 MySQL 目录 db/migration/V3__create_sys_auth_token.sql 语义等价
-- 只保存令牌摘要，不保存明文；清理走物理删除，is_deleted 恒为 0
CREATE TABLE IF NOT EXISTS sys_auth_token
(
    id            INTEGER PRIMARY KEY AUTOINCREMENT,                      -- 主键ID
    user_id       INTEGER NOT NULL DEFAULT 0,                             -- 所属用户ID
    token_hash    TEXT    NOT NULL DEFAULT '',                            -- 刷新令牌SHA-256摘要（64位小写十六进制）
    family_id     TEXT    NOT NULL DEFAULT '',                            -- 轮换族标识（UUIDv4）
    status        INTEGER NOT NULL DEFAULT 1,                             -- 状态：0-已作废，1-有效
    revoke_reason TEXT    NOT NULL DEFAULT '',                            -- 作废原因：ROTATE/LOGOUT/REUSE/EXPIRED/PASSWORD_CHANGED/DISABLED，空串表示未作废
    client_ip     TEXT    NOT NULL DEFAULT '',                            -- 签发客户端IP
    user_agent    TEXT    NOT NULL DEFAULT '',                            -- 签发客户端标识
    expire_time   TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 过期时间
    create_time   TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 创建时间
    update_time   TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 更新时间
    create_user_id INTEGER NOT NULL DEFAULT 0,                            -- 创建人ID
    update_user_id INTEGER NOT NULL DEFAULT 0,                            -- 更新人ID
    is_deleted    INTEGER NOT NULL DEFAULT 0                              -- 软删除标记：0-未删除，1-已删除
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_auth_token_token_hash ON sys_auth_token (token_hash);
CREATE INDEX IF NOT EXISTS idx_sys_auth_token_family_id ON sys_auth_token (family_id);
CREATE INDEX IF NOT EXISTS idx_sys_auth_token_user_status ON sys_auth_token (user_id, status);
CREATE INDEX IF NOT EXISTS idx_sys_auth_token_expire_time ON sys_auth_token (expire_time);

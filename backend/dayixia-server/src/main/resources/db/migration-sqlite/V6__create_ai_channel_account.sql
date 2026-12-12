-- 渠道管理（版本 6，SQLite 方言）：渠道账号表与平台种子
-- 与 MySQL 目录 db/migration/V6__create_ai_channel_account.sql 语义等价
-- MySQL 的生成列在 SQLite 用部分唯一索引表达：只约束未删除记录

CREATE TABLE IF NOT EXISTS ai_channel_account
(
    id                INTEGER PRIMARY KEY AUTOINCREMENT,                      -- 主键ID
    channel_type      TEXT    NOT NULL DEFAULT '',                            -- 渠道类型：PLATFORM、QQ
    account_key       TEXT    NOT NULL DEFAULT '' COLLATE NOCASE,             -- 渠道内账号标识，未删除记录内唯一
    display_name      TEXT    NOT NULL DEFAULT '',                            -- 展示名称
    status            INTEGER NOT NULL DEFAULT 1,                             -- 状态：0-停用，1-启用
    credential_cipher TEXT    NOT NULL DEFAULT '',                            -- 渠道凭证密文；平台账号为空
    ext_params        TEXT    NOT NULL DEFAULT '{}' CHECK (json_valid(ext_params)), -- 渠道扩展参数JSON
    sort              INTEGER NOT NULL DEFAULT 0,                             -- 展示排序，升序
    create_time       TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 创建时间
    update_time       TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 更新时间
    create_user_id    INTEGER NOT NULL DEFAULT 0,                             -- 创建人ID
    update_user_id    INTEGER NOT NULL DEFAULT 0,                             -- 更新人ID
    is_deleted        INTEGER NOT NULL DEFAULT 0                              -- 软删除标记：0-未删除，1-已删除
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_ai_channel_account_active_key
    ON ai_channel_account (channel_type, account_key) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_ai_channel_account_type_status
    ON ai_channel_account (channel_type, status, is_deleted);

INSERT INTO ai_channel_account
(channel_type, account_key, display_name, status, credential_cipher, ext_params, sort)
SELECT 'PLATFORM', 'platform-default', '平台用户端', 1, '', '{}', 0
WHERE NOT EXISTS (SELECT 1
                  FROM ai_channel_account
                  WHERE channel_type = 'PLATFORM'
                    AND account_key = 'platform-default'
                    AND is_deleted = 0);

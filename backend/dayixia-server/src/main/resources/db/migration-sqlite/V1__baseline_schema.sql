-- 基线结构（版本 1，SQLite 方言）：用户账号表、AI 接入通道表、AI 模型表
-- 与 MySQL 目录 db/migration/V1__baseline_schema.sql 语义等价：不新增表、不新增字段、不改索引命名
-- 改写口径：
--   bigint unsigned AUTO_INCREMENT → INTEGER PRIMARY KEY AUTOINCREMENT（主键回填依赖 JDBC 生成键）
--   列 COMMENT / ENGINE / CHARSET → 删除，说明保留在 SQL 注释里（SQLite 无列注释）
--   datetime → TEXT，默认值用 datetime('now','localtime')：SQLite 的 CURRENT_TIMESTAMP 是 UTC，
--     与审计字段填充器写入的 JVM 本地时区不一致，同列混存两种时区会让时间语义失真
--   json → TEXT + CHECK (json_valid(...))，默认值保持 JSON 对象
--   表内 UNIQUE KEY / KEY → 独立 CREATE UNIQUE INDEX / CREATE INDEX
--   utf8mb4_unicode_ci → COLLATE NOCASE（保持唯一性与等值查询的大小写不敏感语义）
-- 脚本内不写事务控制语句、不写 schema 前缀：SQLite 单库、无并发迁移锁
-- 已执行脚本只读：结构变更一律新增版本，禁止修改本文件

-- 用户模块：用户账号表
CREATE TABLE IF NOT EXISTS sys_user
(
    id              INTEGER PRIMARY KEY AUTOINCREMENT,                     -- 主键ID
    username        TEXT    NOT NULL DEFAULT '' COLLATE NOCASE,            -- 用户名，唯一且大小写不敏感
    email           TEXT    NOT NULL DEFAULT '' COLLATE NOCASE,            -- 邮箱，唯一且大小写不敏感
    password        TEXT    NOT NULL DEFAULT '',                           -- 密码哈希（BCrypt）
    nickname        TEXT    NOT NULL DEFAULT '',                           -- 昵称
    avatar          TEXT    NOT NULL DEFAULT '',                           -- 头像URL
    role            TEXT    NOT NULL DEFAULT 'user',                       -- 角色：user-普通用户，admin-管理员
    status          INTEGER NOT NULL DEFAULT 1,                            -- 状态：0-禁用，1-正常
    last_login_time TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 最近登录时间
    create_time     TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 创建时间
    update_time     TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 更新时间
    create_user_id  INTEGER NOT NULL DEFAULT 0,                            -- 创建人ID
    update_user_id  INTEGER NOT NULL DEFAULT 0,                            -- 更新人ID
    is_deleted      INTEGER NOT NULL DEFAULT 0                             -- 软删除标记：0-未删除，1-已删除
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_user_username ON sys_user (username);
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_user_email ON sys_user (email);
CREATE INDEX IF NOT EXISTS idx_sys_user_status_create_time ON sys_user (status, create_time);

-- 模型配置管理：接入通道表
CREATE TABLE IF NOT EXISTS ai_channel
(
    id             INTEGER PRIMARY KEY AUTOINCREMENT,                      -- 主键ID
    brand          TEXT    NOT NULL DEFAULT '',                            -- 厂商/品牌，仅用于展示分组
    name           TEXT    NOT NULL DEFAULT '' COLLATE NOCASE,             -- 接入通道名称，全局唯一
    protocol       TEXT    NOT NULL DEFAULT 'OPENAI_COMPATIBLE',           -- 协议：OPENAI_COMPATIBLE-OpenAI兼容
    base_url       TEXT    NOT NULL DEFAULT '',                            -- 接口基址，含版本路径，末尾无斜杠
    api_key_cipher TEXT    NOT NULL DEFAULT '',                            -- API Key 密文（AES-256-GCM，Base64）
    ext_params     TEXT    NOT NULL DEFAULT '{}' CHECK (json_valid(ext_params)), -- 连接/协议级扩展参数，JSON 对象
    status         INTEGER NOT NULL DEFAULT 1,                             -- 状态：0-停用，1-启用
    sort           INTEGER NOT NULL DEFAULT 0,                             -- 排序值，升序
    create_time    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 创建时间
    update_time    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 更新时间
    create_user_id INTEGER NOT NULL DEFAULT 0,                             -- 创建人ID
    update_user_id INTEGER NOT NULL DEFAULT 0,                             -- 更新人ID
    is_deleted     INTEGER NOT NULL DEFAULT 0                              -- 软删除标记：0-未删除，1-已删除
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_ai_channel_name ON ai_channel (name);
CREATE INDEX IF NOT EXISTS idx_ai_channel_brand_sort ON ai_channel (brand, sort);

-- 模型配置管理：模型表
CREATE TABLE IF NOT EXISTS ai_model
(
    id                INTEGER PRIMARY KEY AUTOINCREMENT,                   -- 主键ID
    channel_id        INTEGER NOT NULL DEFAULT 0,                          -- 所属接入通道ID
    model_key         TEXT    NOT NULL DEFAULT '' COLLATE NOCASE,          -- 厂商模型标识，同通道内唯一
    display_name      TEXT    NOT NULL DEFAULT '',                         -- 模型展示名
    input_modalities  TEXT    NOT NULL DEFAULT 'TEXT',                     -- 输入模态，逗号分隔：TEXT/IMAGE/AUDIO/VIDEO
    output_modalities TEXT    NOT NULL DEFAULT 'TEXT',                     -- 输出模态，逗号分隔：TEXT/IMAGE/AUDIO/VIDEO
    temperature       NUMERIC NOT NULL DEFAULT 1.00,                       -- 温度，0.00-2.00
    max_tokens        INTEGER NOT NULL DEFAULT 0,                          -- 最大输出长度，0-表示使用模型默认上限
    ext_params        TEXT    NOT NULL DEFAULT '{}' CHECK (json_valid(ext_params)), -- 调用级扩展参数，JSON 对象
    is_default        INTEGER NOT NULL DEFAULT 0,                          -- 默认标记：0-否，1-是，全表至多一行为1
    status            INTEGER NOT NULL DEFAULT 1,                          -- 状态：0-停用，1-启用
    sort              INTEGER NOT NULL DEFAULT 0,                          -- 排序值，升序
    create_time       TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 创建时间
    update_time       TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 更新时间
    create_user_id    INTEGER NOT NULL DEFAULT 0,                          -- 创建人ID
    update_user_id    INTEGER NOT NULL DEFAULT 0,                          -- 更新人ID
    is_deleted        INTEGER NOT NULL DEFAULT 0                           -- 软删除标记：0-未删除，1-已删除
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_ai_model_channel_model ON ai_model (channel_id, model_key);
CREATE INDEX IF NOT EXISTS idx_ai_model_channel_status_sort ON ai_model (channel_id, status, sort);
CREATE INDEX IF NOT EXISTS idx_ai_model_default ON ai_model (is_default);

-- 智能体渠道绑定底座（版本 5，SQLite 方言）：智能体主表、模型关系表、渠道绑定表
-- 与 MySQL 目录 db/migration/V5__create_ai_agent.sql 语义等价
-- MySQL 的生成列在 SQLite 用部分唯一索引表达：只约束未删除记录
-- 渠道账号表 ai_channel_account 由 V6 创建；技能 / 工具关系表一并建齐，供智能体专题补齐代码

CREATE TABLE IF NOT EXISTS ai_agent
(
    id                  INTEGER PRIMARY KEY AUTOINCREMENT,                      -- 主键ID
    name                TEXT    NOT NULL DEFAULT '' COLLATE NOCASE,             -- 智能体名称，未删除记录内唯一
    description         TEXT    NOT NULL DEFAULT '',                           -- 简介
    icon                TEXT    NOT NULL DEFAULT '',                           -- 图标key或emoji
    system_prompt       TEXT    NOT NULL DEFAULT '',                           -- 系统提示词
    welcome_message     TEXT    NOT NULL DEFAULT '',                           -- 欢迎语
    suggested_questions TEXT    NOT NULL DEFAULT '[]' CHECK (json_valid(suggested_questions)), -- 推荐问题JSON数组
    status              INTEGER NOT NULL DEFAULT 1,                            -- 状态：0-停用，1-启用
    sort                INTEGER NOT NULL DEFAULT 0,                            -- 排序值，升序
    create_time         TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 创建时间
    update_time         TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 更新时间
    create_user_id      INTEGER NOT NULL DEFAULT 0,                            -- 创建人ID
    update_user_id      INTEGER NOT NULL DEFAULT 0,                            -- 更新人ID
    is_deleted          INTEGER NOT NULL DEFAULT 0                             -- 软删除标记：0-未删除，1-已删除
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_ai_agent_active_name ON ai_agent (name) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_ai_agent_status_sort ON ai_agent (status, sort, name);

CREATE TABLE IF NOT EXISTS ai_agent_model
(
    id               INTEGER PRIMARY KEY AUTOINCREMENT,                        -- 主键ID
    agent_id         INTEGER NOT NULL DEFAULT 0,                               -- 智能体ID
    model_id         INTEGER NOT NULL DEFAULT 0,                               -- 模型ID
    is_default       INTEGER NOT NULL DEFAULT 0,                               -- 是否默认模型：0-否，1-是
    sort             INTEGER NOT NULL DEFAULT 0,                               -- 展示顺序，升序
    create_time      TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),  -- 创建时间
    update_time      TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),  -- 更新时间
    create_user_id   INTEGER NOT NULL DEFAULT 0,                               -- 创建人ID
    update_user_id   INTEGER NOT NULL DEFAULT 0,                               -- 更新人ID
    is_deleted       INTEGER NOT NULL DEFAULT 0                                -- 软删除标记：0-未删除，1-已删除
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_ai_agent_model_agent_active_model
    ON ai_agent_model (agent_id, model_id) WHERE is_deleted = 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_ai_agent_model_agent_active_default
    ON ai_agent_model (agent_id) WHERE is_deleted = 0 AND is_default = 1;
CREATE INDEX IF NOT EXISTS idx_ai_agent_model_agent_id ON ai_agent_model (agent_id, is_deleted, sort);
CREATE INDEX IF NOT EXISTS idx_ai_agent_model_model_id ON ai_agent_model (model_id, is_deleted);

CREATE TABLE IF NOT EXISTS ai_agent_skill
(
    id               INTEGER PRIMARY KEY AUTOINCREMENT,                        -- 主键ID
    agent_id         INTEGER NOT NULL DEFAULT 0,                               -- 智能体ID
    skill_id         INTEGER NOT NULL DEFAULT 0,                               -- 技能ID
    skill_name       TEXT    NOT NULL DEFAULT '',                              -- 挂载时的技能名称快照
    create_time      TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),  -- 创建时间
    update_time      TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),  -- 更新时间
    create_user_id   INTEGER NOT NULL DEFAULT 0,                               -- 创建人ID
    update_user_id   INTEGER NOT NULL DEFAULT 0,                               -- 更新人ID
    is_deleted       INTEGER NOT NULL DEFAULT 0                                -- 软删除标记：0-未删除，1-已删除
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_ai_agent_skill_agent_active_skill
    ON ai_agent_skill (agent_id, skill_id) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_ai_agent_skill_agent_id ON ai_agent_skill (agent_id, is_deleted);
CREATE INDEX IF NOT EXISTS idx_ai_agent_skill_skill_id ON ai_agent_skill (skill_id, is_deleted);

CREATE TABLE IF NOT EXISTS ai_agent_tool
(
    id               INTEGER PRIMARY KEY AUTOINCREMENT,                        -- 主键ID
    agent_id         INTEGER NOT NULL DEFAULT 0,                               -- 智能体ID
    tool_key         TEXT    NOT NULL DEFAULT '',                              -- 工具key，如READ_FILE
    create_time      TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),  -- 创建时间
    update_time      TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),  -- 更新时间
    create_user_id   INTEGER NOT NULL DEFAULT 0,                               -- 创建人ID
    update_user_id   INTEGER NOT NULL DEFAULT 0,                               -- 更新人ID
    is_deleted       INTEGER NOT NULL DEFAULT 0                                -- 软删除标记：0-未删除，1-已删除
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_ai_agent_tool_agent_active_key
    ON ai_agent_tool (agent_id, tool_key) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_ai_agent_tool_agent_id ON ai_agent_tool (agent_id, is_deleted);

CREATE TABLE IF NOT EXISTS ai_agent_binding
(
    id                 INTEGER PRIMARY KEY AUTOINCREMENT,                      -- 主键ID
    agent_id           INTEGER NOT NULL DEFAULT 0,                             -- 智能体ID
    channel_account_id INTEGER NOT NULL DEFAULT 0,                             -- 渠道账号ID
    create_time        TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 创建时间
    update_time        TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 更新时间
    create_user_id     INTEGER NOT NULL DEFAULT 0,                             -- 创建人ID
    update_user_id     INTEGER NOT NULL DEFAULT 0,                             -- 更新人ID
    is_deleted         INTEGER NOT NULL DEFAULT 0                              -- 软删除标记：0-未删除，1-已删除
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_ai_agent_binding_active_channel
    ON ai_agent_binding (channel_account_id) WHERE is_deleted = 0;
CREATE INDEX IF NOT EXISTS idx_ai_agent_binding_agent_id ON ai_agent_binding (agent_id, is_deleted);
CREATE INDEX IF NOT EXISTS idx_ai_agent_binding_channel_account_id ON ai_agent_binding (channel_account_id, is_deleted);

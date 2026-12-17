-- 平台基线结构（SQLite 方言），与 MySQL 目录 V1__baseline_schema.sql 语义等价
-- 改写口径：
--   bigint unsigned AUTO_INCREMENT → INTEGER PRIMARY KEY AUTOINCREMENT（主键回填依赖 JDBC 生成键）
--   列 COMMENT / ENGINE / CHARSET → 删除，说明保留在 SQL 注释里（SQLite 无列注释）
--   datetime → TEXT，默认值用 datetime('now','localtime')：SQLite 的 CURRENT_TIMESTAMP 是 UTC，
--     与审计字段填充器写入的 JVM 本地时区不一致，同列混存两种时区会让时间语义失真
--   json → TEXT + CHECK (json_valid(...))，默认值保持 JSON 对象
--   表内 UNIQUE KEY / KEY → 独立 CREATE UNIQUE INDEX / CREATE INDEX
--   utf8mb4_unicode_ci → COLLATE NOCASE（保持唯一性与等值查询的大小写不敏感语义）
-- 脚本内不写事务控制语句、不写 schema 前缀：SQLite 单库、无并发迁移锁

-- 用户模块：用户账号表
CREATE TABLE sys_user
(
    id                 INTEGER PRIMARY KEY AUTOINCREMENT,                       -- 主键ID
    username           TEXT    NOT NULL DEFAULT '' COLLATE NOCASE,              -- 用户名，唯一且大小写不敏感
    email              TEXT    NOT NULL DEFAULT '' COLLATE NOCASE,              -- 邮箱，唯一且大小写不敏感
    password           TEXT    NOT NULL DEFAULT '',                             -- 密码哈希（BCrypt）
    nickname           TEXT    NOT NULL DEFAULT '',                             -- 昵称
    avatar_resource_id INTEGER NOT NULL DEFAULT 0,                              -- 头像资源ID
    role               TEXT    NOT NULL DEFAULT 'user',                         -- 角色：user-普通用户，admin-管理员
    status             INTEGER NOT NULL DEFAULT 1,                              -- 状态：0-禁用，1-正常
    last_login_time    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 最近登录时间
    create_time        TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 创建时间
    update_time        TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 更新时间
    create_user_id     INTEGER NOT NULL DEFAULT 0,                              -- 创建人ID
    update_user_id     INTEGER NOT NULL DEFAULT 0,                              -- 更新人ID
    is_deleted         INTEGER NOT NULL DEFAULT 0                               -- 软删除标记：0-未删除，1-已删除
);

CREATE UNIQUE INDEX uk_sys_user_username ON sys_user (username);
CREATE UNIQUE INDEX uk_sys_user_email ON sys_user (email);
CREATE INDEX idx_sys_user_status_create_time ON sys_user (status, create_time);

-- 模型配置管理：接入通道表
CREATE TABLE ai_channel
(
    id             INTEGER PRIMARY KEY AUTOINCREMENT,                            -- 主键ID
    brand          TEXT    NOT NULL DEFAULT '',                                  -- 厂商/品牌，仅用于展示分组
    name           TEXT    NOT NULL DEFAULT '' COLLATE NOCASE,                   -- 接入通道名称，全局唯一
    protocol       TEXT    NOT NULL DEFAULT 'OPENAI_COMPATIBLE',                 -- 协议：OPENAI_COMPATIBLE-OpenAI兼容
    base_url       TEXT    NOT NULL DEFAULT '',                                  -- 接口基址，含版本路径，末尾无斜杠
    api_key_cipher TEXT    NOT NULL DEFAULT '',                                  -- API Key 密文（AES-256-GCM，Base64）
    ext_params     TEXT    NOT NULL DEFAULT '{}' CHECK (json_valid(ext_params)), -- 连接/协议级扩展参数，JSON 对象
    status         INTEGER NOT NULL DEFAULT 1,                                   -- 状态：0-停用，1-启用
    sort           INTEGER NOT NULL DEFAULT 0,                                   -- 排序值，升序
    create_time    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),      -- 创建时间
    update_time    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),      -- 更新时间
    create_user_id INTEGER NOT NULL DEFAULT 0,                                   -- 创建人ID
    update_user_id INTEGER NOT NULL DEFAULT 0,                                   -- 更新人ID
    is_deleted     INTEGER NOT NULL DEFAULT 0                                    -- 软删除标记：0-未删除，1-已删除
);

CREATE UNIQUE INDEX uk_ai_channel_name ON ai_channel (name);
CREATE INDEX idx_ai_channel_brand_sort ON ai_channel (brand, sort);

-- 模型配置管理：模型表
CREATE TABLE ai_model
(
    id                INTEGER PRIMARY KEY AUTOINCREMENT,                            -- 主键ID
    channel_id        INTEGER NOT NULL DEFAULT 0,                                   -- 所属接入通道ID
    model_key         TEXT    NOT NULL DEFAULT '' COLLATE NOCASE,                   -- 厂商模型标识，同通道内唯一
    display_name      TEXT    NOT NULL DEFAULT '',                                  -- 模型展示名
    input_modalities  TEXT    NOT NULL DEFAULT 'TEXT',                              -- 输入模态，逗号分隔：TEXT/IMAGE/AUDIO/VIDEO
    output_modalities TEXT    NOT NULL DEFAULT 'TEXT',                              -- 输出模态，逗号分隔：TEXT/IMAGE/AUDIO/VIDEO
    temperature       NUMERIC NOT NULL DEFAULT 1.00,                                -- 温度，0.00-2.00
    max_tokens        INTEGER NOT NULL DEFAULT 0,                                   -- 最大输出长度，0-表示使用模型默认上限
    ext_params        TEXT    NOT NULL DEFAULT '{}' CHECK (json_valid(ext_params)), -- 调用级扩展参数，JSON 对象
    is_default        INTEGER NOT NULL DEFAULT 0,                                   -- 默认标记：0-否，1-是，全表至多一行为1
    status            INTEGER NOT NULL DEFAULT 1,                                   -- 状态：0-停用，1-启用
    sort              INTEGER NOT NULL DEFAULT 0,                                   -- 排序值，升序
    create_time       TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),      -- 创建时间
    update_time       TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),      -- 更新时间
    create_user_id    INTEGER NOT NULL DEFAULT 0,                                   -- 创建人ID
    update_user_id    INTEGER NOT NULL DEFAULT 0,                                   -- 更新人ID
    is_deleted        INTEGER NOT NULL DEFAULT 0                                    -- 软删除标记：0-未删除，1-已删除
);

CREATE UNIQUE INDEX uk_ai_model_channel_model ON ai_model (channel_id, model_key);
CREATE INDEX idx_ai_model_channel_status_sort ON ai_model (channel_id, status, sort);
CREATE INDEX idx_ai_model_default ON ai_model (is_default);


-- 令牌治理（版本 3，SQLite 方言）：登录刷新令牌表
-- 与 MySQL 目录 db/migration/V3__create_sys_auth_token.sql 语义等价
-- 只保存令牌摘要，不保存明文；清理走物理删除，is_deleted 恒为 0
CREATE TABLE sys_auth_token
(
    id             INTEGER PRIMARY KEY AUTOINCREMENT,                       -- 主键ID
    user_id        INTEGER NOT NULL DEFAULT 0,                              -- 所属用户ID
    token_hash     TEXT    NOT NULL DEFAULT '',                             -- 刷新令牌SHA-256摘要（64位小写十六进制）
    family_id      TEXT    NOT NULL DEFAULT '',                             -- 轮换族标识（UUIDv4）
    status         INTEGER NOT NULL DEFAULT 1,                              -- 状态：0-已作废，1-有效
    revoke_reason  TEXT    NOT NULL DEFAULT '',                             -- 作废原因：ROTATE/LOGOUT/REUSE/EXPIRED/PASSWORD_CHANGED/DISABLED，空串表示未作废
    client_ip      TEXT    NOT NULL DEFAULT '',                             -- 签发客户端IP
    user_agent     TEXT    NOT NULL DEFAULT '',                             -- 签发客户端标识
    expire_time    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 过期时间
    create_time    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 创建时间
    update_time    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 更新时间
    create_user_id INTEGER NOT NULL DEFAULT 0,                              -- 创建人ID
    update_user_id INTEGER NOT NULL DEFAULT 0,                              -- 更新人ID
    is_deleted     INTEGER NOT NULL DEFAULT 0                               -- 软删除标记：0-未删除，1-已删除
);

CREATE UNIQUE INDEX uk_sys_auth_token_token_hash ON sys_auth_token (token_hash);
CREATE INDEX idx_sys_auth_token_family_id ON sys_auth_token (family_id);
CREATE INDEX idx_sys_auth_token_user_status ON sys_auth_token (user_id, status);
CREATE INDEX idx_sys_auth_token_expire_time ON sys_auth_token (expire_time);


-- 技能管理（版本 4，SQLite 方言）：技能表与技能资源表
-- 与 MySQL 目录 db/migration/V4__create_ai_skill.sql 语义等价：不新增表、不新增字段、不改索引命名
-- 只保存元数据与文件索引：SKILL.md 正文与资源内容通过 resource_id 读取
-- MySQL 的生成列 active_name 在 SQLite 用部分唯一索引表达：未删除记录名称唯一，软删除后名称可复用

CREATE TABLE ai_skill
(
    id             INTEGER PRIMARY KEY AUTOINCREMENT,                          -- 主键ID
    name           TEXT    NOT NULL DEFAULT '' COLLATE NOCASE,                 -- 技能名称，kebab-case，未删除记录内唯一
    description    TEXT    NOT NULL DEFAULT '',                                -- 路由描述，目录渲染时按配置截断
    when_to_use    TEXT    NOT NULL DEFAULT '',                                -- 使用提示，仅管理台展示
    metadata       TEXT    NOT NULL DEFAULT '{}' CHECK (json_valid(metadata)), -- frontmatter 元数据，JSON 对象
    status         INTEGER NOT NULL DEFAULT 1,                                 -- 状态：0-停用，1-启用
    sort           INTEGER NOT NULL DEFAULT 0,                                 -- 排序值，0-9999，升序
    source_type    TEXT    NOT NULL DEFAULT 'UPLOAD',                          -- 来源：UPLOAD/GITHUB/URL
    source_url     TEXT    NOT NULL DEFAULT '',                                -- 来源地址（不含查询串）
    source_ref     TEXT    NOT NULL DEFAULT '',                                -- 实际分支/标签/提交，供重新同步
    source_path    TEXT    NOT NULL DEFAULT '',                                -- 仓库内子路径
    package_digest TEXT    NOT NULL DEFAULT '',                                -- 包摘要 SHA-256
    resource_id    INTEGER NOT NULL,                                           -- 技能版本资源ID
    entry_size     INTEGER NOT NULL DEFAULT 0,                                 -- SKILL.md 的 UTF-8 字节数
    entry_sha256   TEXT    NOT NULL DEFAULT '',                                -- SKILL.md 内容摘要
    file_count     INTEGER NOT NULL DEFAULT 0,                                 -- 资源文件数（不含 SKILL.md）
    total_size     INTEGER NOT NULL DEFAULT 0,                                 -- 入口与资源总字节数
    revision       INTEGER NOT NULL DEFAULT 1,                                 -- 覆盖导入版本号
    create_time    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),    -- 创建时间
    update_time    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),    -- 更新时间
    create_user_id INTEGER NOT NULL DEFAULT 0,                                 -- 创建人ID
    update_user_id INTEGER NOT NULL DEFAULT 0,                                 -- 更新人ID
    is_deleted     INTEGER NOT NULL DEFAULT 0                                  -- 软删除标记：0-未删除，1-已删除
);

-- 未删除记录的名称唯一：与 MySQL 生成列 active_name 上的唯一索引等价
CREATE UNIQUE INDEX uk_ai_skill_active_name ON ai_skill (name) WHERE is_deleted = 0;
CREATE UNIQUE INDEX uk_ai_skill_resource_id ON ai_skill (resource_id);
CREATE INDEX idx_ai_skill_status_sort ON ai_skill (status, sort, name);
CREATE INDEX idx_ai_skill_source_type ON ai_skill (source_type);

-- 技能管理：技能资源表
-- 资源行是技能包快照，覆盖导入时物理替换；path 保持大小写敏感（对应 MySQL 的 utf8mb4_bin）
CREATE TABLE ai_skill_file
(
    id             INTEGER PRIMARY KEY AUTOINCREMENT,                       -- 主键ID
    skill_id       INTEGER NOT NULL DEFAULT 0,                              -- 所属技能ID
    path           TEXT    NOT NULL DEFAULT '' COLLATE BINARY,              -- 相对技能根的路径，/ 分隔，区分大小写
    size           INTEGER NOT NULL DEFAULT 0,                              -- UTF-8 字节数
    sha256         TEXT    NOT NULL DEFAULT '',                             -- 内容摘要
    create_time    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 创建时间
    update_time    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 更新时间
    create_user_id INTEGER NOT NULL DEFAULT 0,                              -- 创建人ID
    update_user_id INTEGER NOT NULL DEFAULT 0,                              -- 更新人ID
    is_deleted     INTEGER NOT NULL DEFAULT 0                               -- 软删除标记；资源行固定为0
);

CREATE UNIQUE INDEX uk_ai_skill_file_skill_path ON ai_skill_file (skill_id, path);


-- 智能体管理（SQLite 方言）：智能体主表、模型关系表、技能关系表、工具关系表、渠道绑定表
-- 渠道账号表 ai_channel_account 在同脚本内创建，数据由渠道管理模块维护
-- 与 MySQL 目录 db/migration/V1__baseline_schema.sql 语义等价
-- MySQL 的生成列在 SQLite 用部分唯一索引表达：只约束未删除记录

CREATE TABLE IF NOT EXISTS ai_agent
(
    id                  INTEGER PRIMARY KEY AUTOINCREMENT,                      -- 主键ID
    name                TEXT    NOT NULL DEFAULT '' COLLATE NOCASE,             -- 智能体名称，未删除记录内唯一
    description         TEXT    NOT NULL DEFAULT '',                           -- 简介
    icon                TEXT    NOT NULL DEFAULT '',                           -- 图标key或emoji
    system_prompt       TEXT    NOT NULL,                                      -- 系统提示词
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


-- 渠道管理（SQLite 方言）：渠道账号表与平台种子
-- 与 MySQL 目录 db/migration/V1__baseline_schema.sql 语义等价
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


-- 技能导入与同步增强：暂存批次索引与候选索引
-- 暂存内容不属于正式技能库；清理成功后物理删除索引行，不引入「已清理」状态
-- 不存暂存目录绝对路径：目录由 batch_id 在暂存根下派生，外部不接受文件位置入参
-- 路径类列用 COLLATE BINARY，对应 MySQL 的 utf8mb4_bin（区分大小写）

CREATE TABLE ai_skill_import_batch
(
    batch_id            TEXT    NOT NULL COLLATE BINARY,                            -- 批次标识，32位小写十六进制UUID
    purpose             TEXT    NOT NULL DEFAULT 'IMPORT',                          -- 用途：IMPORT-管理员导入，RESYNC-重新同步一次性批次
    status              TEXT    NOT NULL DEFAULT 'PREPARING',                       -- 状态：PREPARING/SELECTABLE/PARTIAL/COMMITTED/EXPIRED/ABANDONED/FAILED
    source_type         TEXT    NOT NULL DEFAULT 'UPLOAD',                          -- 来源：UPLOAD/GITHUB/URL
    source_url          TEXT    NOT NULL DEFAULT '',                                -- 归一化来源地址（不含查询串）；上传为空串
    source_ref          TEXT    NOT NULL DEFAULT '',                                -- 实际分支/标签/提交；上传与直链为空串
    scan_root           TEXT    NOT NULL DEFAULT '',                                -- 批次级扫描根；空串表示来源根
    source_file_name    TEXT    NOT NULL DEFAULT '',                                -- 上传来源原始文件名；GITHUB/URL为空串
    package_resource_id INTEGER NOT NULL DEFAULT 0,                                 -- 来源包资源ID
    active_slot         TEXT    NOT NULL DEFAULT '' COLLATE BINARY,                 -- 活跃槽位：owner:<用户ID>占用，released:/resync:<批次ID>不占槽
    archive_bytes       INTEGER NOT NULL DEFAULT 0,                                 -- 来源包落盘字节数
    candidate_total     INTEGER NOT NULL DEFAULT 0,                                 -- 候选技能总数
    warnings            TEXT    NOT NULL DEFAULT '[]' CHECK (json_valid(warnings)), -- 扫描级警告清单
    expires_at          TEXT    NOT NULL,                                           -- 有效期截止时间
    create_time         TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),    -- 创建时间
    update_time         TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),    -- 更新时间，兼保留期起算点
    create_user_id      INTEGER NOT NULL DEFAULT 0,                                 -- 创建人ID，兼批次归属隔离粒度
    update_user_id      INTEGER NOT NULL DEFAULT 0,                                 -- 更新人ID
    is_deleted          INTEGER NOT NULL DEFAULT 0,                                 -- 保留字段，固定0；暂存行物理删除
    PRIMARY KEY (batch_id)
);

-- 单创建者最多一个活跃 IMPORT 批次：唯一槽位由数据库原子裁决
CREATE UNIQUE INDEX uk_batch_active_slot ON ai_skill_import_batch (active_slot);
CREATE INDEX idx_batch_owner_status ON ai_skill_import_batch (create_user_id, status);
CREATE INDEX idx_batch_cleanup ON ai_skill_import_batch (status, expires_at, update_time);

CREATE TABLE ai_skill_import_candidate
(
    id              INTEGER PRIMARY KEY AUTOINCREMENT,                       -- 主键ID
    batch_id        TEXT    NOT NULL DEFAULT '' COLLATE BINARY,              -- 所属批次标识
    root_path       TEXT    NOT NULL DEFAULT '' COLLATE BINARY,              -- 技能根相对路径；根级技能为空串
    source_path     TEXT    NOT NULL DEFAULT '' COLLATE BINARY,              -- 来源内完整技能目录；根级为空串
    skill_name      TEXT    NOT NULL DEFAULT '',                             -- 说明文件解析出的技能名称
    file_count      INTEGER NOT NULL DEFAULT 0,                              -- 该技能目录内允许导入的非锚点文件数
    status          TEXT    NOT NULL DEFAULT 'READY',                        -- 候选状态：READY/INVALID
    message         TEXT    NOT NULL DEFAULT '',                             -- 候选状态技术说明；不承载国际化文案
    last_result     TEXT    NOT NULL DEFAULT '',                             -- 最近一次提交结果；空串表示未提交
    last_error_code INTEGER NOT NULL DEFAULT 0,                              -- 最近一次提交失败码；成功为0
    create_time     TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 创建时间
    update_time     TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 更新时间
    create_user_id  INTEGER NOT NULL DEFAULT 0,                              -- 创建人ID
    update_user_id  INTEGER NOT NULL DEFAULT 0,                              -- 更新人ID
    is_deleted      INTEGER NOT NULL DEFAULT 0                               -- 保留字段，固定0；暂存行物理删除
);

CREATE UNIQUE INDEX uk_candidate_batch_root ON ai_skill_import_candidate (batch_id, root_path);
CREATE INDEX idx_candidate_batch_id ON ai_skill_import_candidate (batch_id, id);


-- 统一文件资源登记与回收状态
CREATE TABLE file_resource
(
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    relative_path   TEXT    NOT NULL DEFAULT '',
    store_type      TEXT    NOT NULL DEFAULT 'LOCAL',
    storage_key     TEXT    NOT NULL DEFAULT '' COLLATE BINARY,
    content_type    TEXT    NOT NULL DEFAULT '',
    size_bytes      INTEGER NOT NULL DEFAULT 0,
    status          TEXT    NOT NULL DEFAULT 'WRITING',
    reason          TEXT    NOT NULL DEFAULT 'OTHER',
    attempts        INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    last_error      TEXT    NOT NULL DEFAULT '',
    create_time     TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    update_time     TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    create_user_id  INTEGER NOT NULL DEFAULT 0,
    update_user_id  INTEGER NOT NULL DEFAULT 0,
    is_deleted      INTEGER NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX uk_file_resource_store_key ON file_resource (store_type, storage_key);
CREATE INDEX idx_file_resource_relative_path ON file_resource (relative_path);
CREATE INDEX idx_file_resource_status_next_attempt_at ON file_resource (status, next_attempt_at);

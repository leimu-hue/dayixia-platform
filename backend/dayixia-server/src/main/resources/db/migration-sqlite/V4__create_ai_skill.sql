-- 技能管理（版本 4，SQLite 方言）：技能表与技能资源表
-- 与 MySQL 目录 db/migration/V4__create_ai_skill.sql 语义等价：不新增表、不新增字段、不改索引命名
-- 只保存元数据与文件索引：SKILL.md 正文与资源内容在技能文件存储中，按 storage_key 读取
-- MySQL 的生成列 active_name 在 SQLite 用部分唯一索引表达：未删除记录名称唯一，软删除后名称可复用

CREATE TABLE IF NOT EXISTS ai_skill
(
    id              INTEGER PRIMARY KEY AUTOINCREMENT,                    -- 主键ID
    name            TEXT    NOT NULL DEFAULT '' COLLATE NOCASE,           -- 技能名称，kebab-case，未删除记录内唯一
    description     TEXT    NOT NULL DEFAULT '',                          -- 路由描述，目录渲染时按配置截断
    when_to_use     TEXT    NOT NULL DEFAULT '',                          -- 使用提示，仅管理台展示
    metadata        TEXT    NOT NULL DEFAULT '{}' CHECK (json_valid(metadata)), -- frontmatter 元数据，JSON 对象
    status          INTEGER NOT NULL DEFAULT 1,                           -- 状态：0-停用，1-启用
    sort            INTEGER NOT NULL DEFAULT 0,                           -- 排序值，0-9999，升序
    source_type     TEXT    NOT NULL DEFAULT 'UPLOAD',                    -- 来源：UPLOAD/GITHUB/URL
    source_url      TEXT    NOT NULL DEFAULT '',                          -- 来源地址（不含查询串）
    source_ref      TEXT    NOT NULL DEFAULT '',                          -- 实际分支/标签/提交，供重新同步
    source_path     TEXT    NOT NULL DEFAULT '',                          -- 仓库内子路径
    package_digest  TEXT    NOT NULL DEFAULT '',                          -- 包摘要 SHA-256
    storage_key     TEXT    NOT NULL DEFAULT '',                          -- 技能文件目录键，不对外暴露
    entry_size      INTEGER NOT NULL DEFAULT 0,                           -- SKILL.md 的 UTF-8 字节数
    entry_sha256    TEXT    NOT NULL DEFAULT '',                          -- SKILL.md 内容摘要
    file_count      INTEGER NOT NULL DEFAULT 0,                           -- 资源文件数（不含 SKILL.md）
    total_size      INTEGER NOT NULL DEFAULT 0,                           -- 入口与资源总字节数
    revision        INTEGER NOT NULL DEFAULT 1,                           -- 覆盖导入版本号
    create_time     TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 创建时间
    update_time     TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 更新时间
    create_user_id  INTEGER NOT NULL DEFAULT 0,                           -- 创建人ID
    update_user_id  INTEGER NOT NULL DEFAULT 0,                           -- 更新人ID
    is_deleted      INTEGER NOT NULL DEFAULT 0                            -- 软删除标记：0-未删除，1-已删除
);

-- 未删除记录的名称唯一：与 MySQL 生成列 active_name 上的唯一索引等价
CREATE UNIQUE INDEX IF NOT EXISTS uk_ai_skill_active_name ON ai_skill (name) WHERE is_deleted = 0;
CREATE UNIQUE INDEX IF NOT EXISTS uk_ai_skill_storage_key ON ai_skill (storage_key);
CREATE INDEX IF NOT EXISTS idx_ai_skill_status_sort ON ai_skill (status, sort, name);
CREATE INDEX IF NOT EXISTS idx_ai_skill_source_type ON ai_skill (source_type);

-- 技能管理：技能资源表
-- 资源行是技能包快照，覆盖导入时物理替换；path 保持大小写敏感（对应 MySQL 的 utf8mb4_bin）
CREATE TABLE IF NOT EXISTS ai_skill_file
(
    id             INTEGER PRIMARY KEY AUTOINCREMENT,                     -- 主键ID
    skill_id       INTEGER NOT NULL DEFAULT 0,                            -- 所属技能ID
    path           TEXT    NOT NULL DEFAULT '' COLLATE BINARY,            -- 相对技能根的路径，/ 分隔，区分大小写
    size           INTEGER NOT NULL DEFAULT 0,                            -- UTF-8 字节数
    sha256         TEXT    NOT NULL DEFAULT '',                           -- 内容摘要
    create_time    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 创建时间
    update_time    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 更新时间
    create_user_id INTEGER NOT NULL DEFAULT 0,                            -- 创建人ID
    update_user_id INTEGER NOT NULL DEFAULT 0,                            -- 更新人ID
    is_deleted     INTEGER NOT NULL DEFAULT 0                             -- 软删除标记；资源行固定为0
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_ai_skill_file_skill_path ON ai_skill_file (skill_id, path);

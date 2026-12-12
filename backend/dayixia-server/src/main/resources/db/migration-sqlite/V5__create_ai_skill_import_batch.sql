-- 技能导入与同步增强（版本 5，SQLite 方言）：暂存批次索引与候选索引
-- 与 MySQL 目录 db/migration/V5__create_ai_skill_import_batch.sql 语义等价：不新增其它表、不改索引命名
-- 暂存内容不属于正式技能库；清理成功后物理删除索引行，不引入「已清理」状态
-- 路径类列用 COLLATE BINARY，对应 MySQL 的 utf8mb4_bin（区分大小写）

CREATE TABLE ai_skill_import_batch
(
    batch_id         TEXT    NOT NULL COLLATE BINARY,                     -- 批次标识，32位小写十六进制UUID
    purpose          TEXT    NOT NULL DEFAULT 'IMPORT',                   -- 用途：IMPORT-管理员导入，RESYNC-重新同步一次性批次
    status           TEXT    NOT NULL DEFAULT 'PREPARING',                -- 状态：PREPARING/SELECTABLE/PARTIAL/COMMITTED/EXPIRED/ABANDONED/FAILED
    source_type      TEXT    NOT NULL DEFAULT 'UPLOAD',                   -- 来源：UPLOAD/GITHUB/URL
    source_url       TEXT    NOT NULL DEFAULT '',                         -- 归一化来源地址（不含查询串）；上传为空串
    source_ref       TEXT    NOT NULL DEFAULT '',                         -- 实际分支/标签/提交；上传与直链为空串
    scan_root        TEXT    NOT NULL DEFAULT '',                         -- 批次级扫描根；空串表示来源根
    source_file_name TEXT    NOT NULL DEFAULT '',                         -- 上传来源原始文件名；GITHUB/URL为空串
    active_slot      TEXT    NOT NULL DEFAULT '' COLLATE BINARY,          -- 活跃槽位：owner:<用户ID>占用，released:/resync:<批次ID>不占槽
    archive_bytes    INTEGER NOT NULL DEFAULT 0,                           -- 来源包落盘字节数
    candidate_total  INTEGER NOT NULL DEFAULT 0,                          -- 候选技能总数
    warnings         TEXT    NOT NULL DEFAULT '[]' CHECK (json_valid(warnings)), -- 扫描级警告清单
    expires_at       TEXT    NOT NULL,                                    -- 有效期截止时间
    create_time      TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 创建时间
    update_time      TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 更新时间，兼保留期起算点
    create_user_id   INTEGER NOT NULL DEFAULT 0,                          -- 创建人ID，兼批次归属隔离粒度
    update_user_id   INTEGER NOT NULL DEFAULT 0,                          -- 更新人ID
    is_deleted       INTEGER NOT NULL DEFAULT 0,                          -- 保留字段，固定0；暂存行物理删除
    PRIMARY KEY (batch_id)
);

-- 单创建者最多一个活跃 IMPORT 批次：唯一槽位由数据库原子裁决
CREATE UNIQUE INDEX uk_batch_active_slot ON ai_skill_import_batch (active_slot);
CREATE INDEX idx_batch_owner_status ON ai_skill_import_batch (create_user_id, status);
CREATE INDEX idx_batch_cleanup ON ai_skill_import_batch (status, expires_at, update_time);

CREATE TABLE ai_skill_import_candidate
(
    id              INTEGER PRIMARY KEY AUTOINCREMENT,                    -- 主键ID
    batch_id        TEXT    NOT NULL DEFAULT '' COLLATE BINARY,           -- 所属批次标识
    root_path       TEXT    NOT NULL DEFAULT '' COLLATE BINARY,           -- 技能根相对路径；根级技能为空串
    source_path     TEXT    NOT NULL DEFAULT '' COLLATE BINARY,           -- 来源内完整技能目录；根级为空串
    skill_name      TEXT    NOT NULL DEFAULT '',                          -- 说明文件解析出的技能名称
    file_count      INTEGER NOT NULL DEFAULT 0,                           -- 该技能目录内允许导入的非锚点文件数
    status          TEXT    NOT NULL DEFAULT 'READY',                     -- 候选状态：READY/INVALID
    message         TEXT    NOT NULL DEFAULT '',                          -- 候选状态技术说明；不承载国际化文案
    last_result     TEXT    NOT NULL DEFAULT '',                          -- 最近一次提交结果；空串表示未提交
    last_error_code INTEGER NOT NULL DEFAULT 0,                           -- 最近一次提交失败码；成功为0
    create_time     TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 创建时间
    update_time     TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')), -- 更新时间
    create_user_id  INTEGER NOT NULL DEFAULT 0,                           -- 创建人ID
    update_user_id  INTEGER NOT NULL DEFAULT 0,                           -- 更新人ID
    is_deleted      INTEGER NOT NULL DEFAULT 0                            -- 保留字段，固定0；暂存行物理删除
);

CREATE UNIQUE INDEX uk_candidate_batch_root ON ai_skill_import_candidate (batch_id, root_path);
CREATE INDEX idx_candidate_batch_id ON ai_skill_import_candidate (batch_id, id);

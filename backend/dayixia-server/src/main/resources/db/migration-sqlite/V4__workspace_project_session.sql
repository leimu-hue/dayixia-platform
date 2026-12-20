-- 口径与 MySQL 对齐：主键 INTEGER AUTOINCREMENT；时间 TEXT 本地时间；
-- 条件唯一约束用部分唯一索引；快照版本与模型调用幂等键使用普通唯一索引；脚本不带事务控制语句与 schema 前缀。
CREATE TABLE ai_workspace
(
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    owner_user_id   INTEGER NOT NULL DEFAULT 0,
    name            TEXT    NOT NULL DEFAULT '个人工作区',
    create_time     TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    update_time     TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    create_user_id  INTEGER NOT NULL DEFAULT 0,
    update_user_id  INTEGER NOT NULL DEFAULT 0,
    is_deleted      INTEGER NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uk_ai_workspace_owner ON ai_workspace (owner_user_id) WHERE is_deleted = 0;

CREATE TABLE ai_project
(
    id                  INTEGER PRIMARY KEY AUTOINCREMENT,
    workspace_id        INTEGER NOT NULL DEFAULT 0,
    name                TEXT    NOT NULL DEFAULT '',
    description         TEXT    NOT NULL DEFAULT '',
    init_source         TEXT    NOT NULL DEFAULT 'BLANK',
    init_status         TEXT    NOT NULL DEFAULT 'READY',
    init_source_url     TEXT    NOT NULL DEFAULT '',
    init_error_code     INTEGER NOT NULL DEFAULT 0,
    init_error_detail   TEXT    NOT NULL DEFAULT '',
    init_attempts       INTEGER NOT NULL DEFAULT 0,
    data_purge_status   TEXT    NOT NULL DEFAULT 'NONE',
    data_purge_attempts INTEGER NOT NULL DEFAULT 0,
    data_purge_next_at  TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    data_purge_error    TEXT    NOT NULL DEFAULT '',
    create_time         TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    update_time         TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    create_user_id      INTEGER NOT NULL DEFAULT 0,
    update_user_id      INTEGER NOT NULL DEFAULT 0,
    is_deleted          INTEGER NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uk_ai_project_workspace_active_name ON ai_project (workspace_id, name) WHERE is_deleted = 0;
CREATE INDEX idx_ai_project_workspace_update ON ai_project (workspace_id, is_deleted, update_time);
CREATE INDEX idx_ai_project_purge ON ai_project (data_purge_status, data_purge_next_at);

CREATE TABLE ai_session
(
    id                 INTEGER PRIMARY KEY AUTOINCREMENT,
    project_id         INTEGER NOT NULL DEFAULT 0,
    title              TEXT    NOT NULL DEFAULT '新会话',
    status             TEXT    NOT NULL DEFAULT 'ACTIVE',
    channel_account_id INTEGER NOT NULL DEFAULT 0,
    generating         INTEGER NOT NULL DEFAULT 0,
    generating_since   TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    active_context_snapshot_id INTEGER NOT NULL DEFAULT 0,
    last_message_at    TEXT    NULL DEFAULT NULL,
    create_time        TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    update_time        TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    create_user_id     INTEGER NOT NULL DEFAULT 0,
    update_user_id     INTEGER NOT NULL DEFAULT 0,
    is_deleted         INTEGER NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uk_ai_session_active_project ON ai_session (project_id) WHERE is_deleted = 0 AND status = 'ACTIVE';
CREATE INDEX idx_ai_session_project_status_time ON ai_session (project_id, is_deleted, status, update_time);
CREATE INDEX idx_ai_session_generating ON ai_session (generating, generating_since);

CREATE TABLE ai_message
(
    id                INTEGER PRIMARY KEY AUTOINCREMENT,
    session_id        INTEGER NOT NULL DEFAULT 0,
    message_type      TEXT    NOT NULL DEFAULT 'USER_INPUT',
    notice_type       TEXT    NOT NULL DEFAULT 'NONE',
    notice_data       TEXT    NOT NULL DEFAULT '{}',
    content           TEXT    NOT NULL DEFAULT '',
    status            TEXT    NOT NULL DEFAULT 'SUCCESS',
    content_version  INTEGER NOT NULL DEFAULT 0,
    tool_calls        TEXT    NOT NULL DEFAULT '[]',
    tool_call_id      TEXT    NOT NULL DEFAULT '',
    tool_name         TEXT    NOT NULL DEFAULT '',
    skill_id          INTEGER NOT NULL DEFAULT 0,
    skill_version_id  INTEGER NOT NULL DEFAULT 0,
    skill_name        TEXT    NOT NULL DEFAULT '',
    skill_revision    INTEGER NOT NULL DEFAULT 0,
    skill_digest      TEXT    NOT NULL DEFAULT '',
    skill_path        TEXT    NOT NULL DEFAULT '',
    agent_id          INTEGER NOT NULL DEFAULT 0,
    agent_name        TEXT    NOT NULL DEFAULT '',
    model_id          INTEGER NOT NULL DEFAULT 0,
    model_name        TEXT    NOT NULL DEFAULT '',
    token_count       INTEGER NOT NULL DEFAULT 0,
    client_message_id TEXT    NOT NULL DEFAULT '',
    error_code        INTEGER NOT NULL DEFAULT 0,
    error_message     TEXT    NOT NULL DEFAULT '',
    create_time       TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    update_time       TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    create_user_id    INTEGER NOT NULL DEFAULT 0,
    update_user_id    INTEGER NOT NULL DEFAULT 0,
    is_deleted        INTEGER NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uk_ai_message_client ON ai_message (session_id, client_message_id) WHERE message_type = 'USER_INPUT';
CREATE INDEX idx_ai_message_session_id ON ai_message (session_id, id);
CREATE INDEX idx_ai_message_skill_version ON ai_message (skill_version_id, message_type);

CREATE TABLE ai_session_skill
(
    id                   INTEGER PRIMARY KEY AUTOINCREMENT,
    session_id           INTEGER NOT NULL DEFAULT 0,
    skill_id             INTEGER NOT NULL DEFAULT 0,
    version_id           INTEGER NOT NULL DEFAULT 0,
    status               TEXT    NOT NULL DEFAULT 'ACTIVE',
    invalid_reason       TEXT    NOT NULL DEFAULT 'NONE',
    description_snapshot TEXT    NOT NULL DEFAULT '',
    invalidated_time     TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    create_time          TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    update_time          TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    create_user_id       INTEGER NOT NULL DEFAULT 0,
    update_user_id       INTEGER NOT NULL DEFAULT 0,
    is_deleted           INTEGER NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uk_ai_session_skill_session_skill ON ai_session_skill (session_id, skill_id);
CREATE INDEX idx_ai_session_skill_skill_status ON ai_session_skill (skill_id, status);
CREATE INDEX idx_ai_session_skill_version_status ON ai_session_skill (version_id, status);

CREATE TABLE ai_context_snapshot
(
    id                         INTEGER PRIMARY KEY AUTOINCREMENT,
    session_id                 INTEGER NOT NULL DEFAULT 0,
    version_no                 INTEGER NOT NULL DEFAULT 1,
    covered_through_message_id INTEGER NOT NULL DEFAULT 0,
    summary_content            TEXT    NOT NULL DEFAULT '',
    model_id                   INTEGER NOT NULL DEFAULT 0,
    model_name                 TEXT    NOT NULL DEFAULT '',
    create_time                TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    update_time                TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    create_user_id             INTEGER NOT NULL DEFAULT 0,
    update_user_id             INTEGER NOT NULL DEFAULT 0,
    is_deleted                 INTEGER NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uk_ai_context_snapshot_session_version ON ai_context_snapshot (session_id, version_no);
CREATE INDEX idx_ai_context_snapshot_session_covered ON ai_context_snapshot (session_id, covered_through_message_id);

CREATE TABLE ai_model_usage_event
(
    id                     INTEGER PRIMARY KEY AUTOINCREMENT,
    session_id             INTEGER NOT NULL DEFAULT 0,
    user_message_id        INTEGER NOT NULL DEFAULT 0,
    call_no                INTEGER NOT NULL DEFAULT 1,
    usage_type             TEXT    NOT NULL DEFAULT 'CHAT',
    model_id               INTEGER NOT NULL DEFAULT 0,
    model_name             TEXT    NOT NULL DEFAULT '',
    prompt_token_count     INTEGER NOT NULL DEFAULT 0,
    completion_token_count INTEGER NOT NULL DEFAULT 0,
    usage_source           TEXT    NOT NULL DEFAULT 'UNAVAILABLE',
    create_time            TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    update_time            TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    create_user_id         INTEGER NOT NULL DEFAULT 0,
    update_user_id         INTEGER NOT NULL DEFAULT 0,
    is_deleted             INTEGER NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uk_ai_model_usage_event_message_call ON ai_model_usage_event (user_message_id, call_no);
CREATE INDEX idx_ai_model_usage_event_session_model_time ON ai_model_usage_event (session_id, model_id, create_time);

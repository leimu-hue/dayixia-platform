-- SQLite 不支持直接修改列默认值：通过重建 sys_user 表完成默认值调整与字段新增，并搬迁存量数据、重建索引
CREATE TABLE sys_user_v7
(
    id                 INTEGER PRIMARY KEY AUTOINCREMENT,
    username           TEXT    NOT NULL DEFAULT '' COLLATE NOCASE,
    email              TEXT    NOT NULL DEFAULT '' COLLATE NOCASE,
    password           TEXT    NOT NULL DEFAULT '',
    nickname           TEXT    NOT NULL DEFAULT '',
    avatar_resource_id INTEGER NOT NULL DEFAULT 0,
    role               TEXT    NOT NULL DEFAULT 'user',
    status             INTEGER NOT NULL DEFAULT 2,
    reject_reason      TEXT    NOT NULL DEFAULT '',
    last_login_time    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    auth_version       INTEGER NOT NULL DEFAULT 0,
    create_time        TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    update_time        TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    create_user_id     INTEGER NOT NULL DEFAULT 0,
    update_user_id     INTEGER NOT NULL DEFAULT 0,
    is_deleted         INTEGER NOT NULL DEFAULT 0
);

INSERT INTO sys_user_v7 (id, username, email, password, nickname, avatar_resource_id, role, status,
                         reject_reason, last_login_time, auth_version, create_time, update_time,
                         create_user_id, update_user_id, is_deleted)
SELECT id, username, email, password, nickname, avatar_resource_id, role, status,
       '', last_login_time, auth_version, create_time, update_time,
       create_user_id, update_user_id, is_deleted
FROM sys_user;

DROP TABLE sys_user;
ALTER TABLE sys_user_v7 RENAME TO sys_user;

CREATE UNIQUE INDEX uk_sys_user_username ON sys_user (username);
CREATE UNIQUE INDEX uk_sys_user_email ON sys_user (email);
CREATE INDEX idx_sys_user_status_create_time ON sys_user (status, create_time);

CREATE TABLE sys_message
(
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id        INTEGER NOT NULL DEFAULT 0,
    channel        TEXT    NOT NULL DEFAULT 'PLATFORM',
    biz_type       TEXT    NOT NULL DEFAULT '',
    biz_id         INTEGER NOT NULL DEFAULT 0,
    title          TEXT    NOT NULL DEFAULT '',
    content        TEXT    NOT NULL DEFAULT '',
    read_time      TEXT    NOT NULL DEFAULT '1970-01-01 00:00:00',
    send_status    INTEGER NOT NULL DEFAULT 0,
    send_time      TEXT    NOT NULL DEFAULT '1970-01-01 00:00:00',
    create_time    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    update_time    TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    create_user_id INTEGER NOT NULL DEFAULT 0,
    update_user_id INTEGER NOT NULL DEFAULT 0,
    is_deleted     INTEGER NOT NULL DEFAULT 0
);

CREATE INDEX idx_sys_message_user_channel_read ON sys_message (user_id, channel, read_time);
CREATE INDEX idx_sys_message_biz ON sys_message (channel, biz_type, biz_id);

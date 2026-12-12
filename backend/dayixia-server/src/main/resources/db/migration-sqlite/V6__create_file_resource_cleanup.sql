CREATE TABLE file_resource_cleanup
(
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    resource_ref    TEXT    NOT NULL COLLATE BINARY,
    store_type      TEXT    NOT NULL DEFAULT 'LOCAL',
    reason          TEXT    NOT NULL DEFAULT 'OTHER',
    status          TEXT    NOT NULL DEFAULT 'PENDING',
    attempts        INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    last_error      TEXT    NOT NULL DEFAULT '',
    create_time     TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    update_time     TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    create_user_id  INTEGER NOT NULL DEFAULT 0,
    update_user_id  INTEGER NOT NULL DEFAULT 0,
    is_deleted      INTEGER NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX uk_file_resource_cleanup_store_type_resource_ref
    ON file_resource_cleanup (store_type, resource_ref);
CREATE INDEX idx_file_resource_cleanup_status_next_attempt_at
    ON file_resource_cleanup (status, next_attempt_at);

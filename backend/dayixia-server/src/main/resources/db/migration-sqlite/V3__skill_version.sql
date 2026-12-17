CREATE TABLE ai_skill_version
(
    id                   INTEGER PRIMARY KEY AUTOINCREMENT,
    skill_id             INTEGER NOT NULL DEFAULT 0,
    revision             INTEGER NOT NULL DEFAULT 0,
    resource_id          INTEGER NOT NULL DEFAULT 0,
    package_digest       TEXT    NOT NULL DEFAULT '',
    description_snapshot TEXT    NOT NULL DEFAULT '',
    when_to_use_snapshot TEXT    NOT NULL DEFAULT '',
    metadata_snapshot    TEXT    NOT NULL DEFAULT '{}',
    entry_size           INTEGER NOT NULL DEFAULT 0,
    entry_sha256         TEXT    NOT NULL DEFAULT '',
    file_count           INTEGER NOT NULL DEFAULT 0,
    total_size           INTEGER NOT NULL DEFAULT 0,
    source_type          TEXT    NOT NULL DEFAULT 'UPLOAD',
    source_url           TEXT    NOT NULL DEFAULT '',
    source_ref           TEXT    NOT NULL DEFAULT '',
    source_path          TEXT    NOT NULL DEFAULT '',
    publish_status       TEXT    NOT NULL DEFAULT 'PUBLISHED',
    base_version_id      INTEGER NOT NULL DEFAULT 0,
    published_time       TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    published_user_id    INTEGER NOT NULL DEFAULT 0,
    publish_note         TEXT    NOT NULL DEFAULT '',
    create_time          TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    update_time          TEXT    NOT NULL DEFAULT (datetime('now', 'localtime')),
    create_user_id       INTEGER NOT NULL DEFAULT 0,
    update_user_id       INTEGER NOT NULL DEFAULT 0,
    is_deleted           INTEGER NOT NULL DEFAULT 0,
    active_revision      INTEGER GENERATED ALWAYS AS (CASE WHEN is_deleted = 0 THEN revision ELSE NULL END) STORED
);
CREATE UNIQUE INDEX uk_ai_skill_version_skill_active_revision ON ai_skill_version (skill_id, active_revision);
CREATE UNIQUE INDEX uk_ai_skill_version_resource ON ai_skill_version (resource_id);
CREATE INDEX idx_ai_skill_version_skill_revision ON ai_skill_version (skill_id, revision);
CREATE INDEX idx_ai_skill_version_skill_status_deleted_revision
    ON ai_skill_version (skill_id, publish_status, is_deleted, revision);

ALTER TABLE ai_skill
    ADD COLUMN current_version_id INTEGER NOT NULL DEFAULT 0;
DROP INDEX uk_ai_skill_resource_id;
ALTER TABLE ai_skill_file
    ADD COLUMN version_id INTEGER NOT NULL DEFAULT 0;
DROP INDEX uk_ai_skill_file_skill_path;

INSERT INTO ai_skill_version (skill_id, revision, resource_id, package_digest,
                              description_snapshot, when_to_use_snapshot, metadata_snapshot,
                              entry_size, entry_sha256, file_count, total_size,
                              source_type, source_url, source_ref, source_path,
                              publish_status, base_version_id, published_time, published_user_id,
                              publish_note, create_time, update_time, create_user_id, update_user_id,
                              is_deleted)
SELECT s.id,
       s.revision,
       s.resource_id,
       s.package_digest,
       s.description,
       s.when_to_use,
       s.metadata,
       s.entry_size,
       s.entry_sha256,
       s.file_count,
       s.total_size,
       s.source_type,
       s.source_url,
       s.source_ref,
       s.source_path,
       'PUBLISHED',
       0,
       s.create_time,
       s.create_user_id,
       '',
       s.create_time,
       s.update_time,
       s.create_user_id,
       s.update_user_id,
       0
FROM ai_skill s
WHERE s.is_deleted = 0;

UPDATE ai_skill
SET current_version_id = (SELECT v.id
                          FROM ai_skill_version v
                          WHERE v.skill_id = ai_skill.id
                            AND v.revision = ai_skill.revision)
WHERE is_deleted = 0;

UPDATE ai_skill_file
SET version_id = COALESCE((SELECT v.id
                           FROM ai_skill_version v
                           WHERE v.skill_id = ai_skill_file.skill_id), 0);

DELETE
FROM ai_skill_file
WHERE version_id = 0;
CREATE UNIQUE INDEX uk_ai_skill_file_version_path ON ai_skill_file (version_id, path);
CREATE INDEX idx_ai_skill_file_skill_id ON ai_skill_file (skill_id);

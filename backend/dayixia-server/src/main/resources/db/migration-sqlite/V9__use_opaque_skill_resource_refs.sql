DROP INDEX uk_ai_skill_storage_key;
ALTER TABLE ai_skill RENAME COLUMN storage_key TO resource_ref;
CREATE UNIQUE INDEX uk_ai_skill_resource_ref ON ai_skill (resource_ref);

ALTER TABLE ai_skill_import_batch
    ADD COLUMN package_resource_ref TEXT NOT NULL DEFAULT '';

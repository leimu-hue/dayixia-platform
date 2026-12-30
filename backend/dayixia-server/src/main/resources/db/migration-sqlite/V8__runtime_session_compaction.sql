ALTER TABLE ai_session
    ADD COLUMN event_version INTEGER NOT NULL DEFAULT 0;

ALTER TABLE ai_context_snapshot
    ADD COLUMN compaction_mode TEXT NOT NULL DEFAULT 'WINDOW';

ALTER TABLE ai_context_snapshot
    ADD COLUMN trigger_type TEXT NOT NULL DEFAULT '';

ALTER TABLE ai_context_snapshot
    ADD COLUMN trigger_value INTEGER NOT NULL DEFAULT 0;

ALTER TABLE ai_context_snapshot
    ADD COLUMN window_size INTEGER NOT NULL DEFAULT 0;

UPDATE ai_context_snapshot
SET compaction_mode = 'MODEL_SUMMARY'
WHERE summary_content <> '' AND compaction_mode = 'WINDOW';

ALTER TABLE ai_agent
    ADD COLUMN compaction_config TEXT NOT NULL DEFAULT '{}';

ALTER TABLE ai_model
    ADD COLUMN context_window_tokens INTEGER NOT NULL DEFAULT 262144;

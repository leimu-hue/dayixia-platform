ALTER TABLE `ai_session`
    ADD COLUMN `event_version` bigint NOT NULL DEFAULT 0 COMMENT '会话事件版本，用于事件追加与压缩CAS' AFTER `active_context_snapshot_id`;

ALTER TABLE `ai_context_snapshot`
    ADD COLUMN `compaction_mode` varchar(16) NOT NULL DEFAULT 'WINDOW' COMMENT '压缩方式：WINDOW/MODEL_SUMMARY' AFTER `model_name`,
    ADD COLUMN `trigger_type` varchar(16) NOT NULL DEFAULT '' COMMENT '压缩触发方式快照' AFTER `compaction_mode`,
    ADD COLUMN `trigger_value` int NOT NULL DEFAULT 0 COMMENT '压缩触发阈值快照' AFTER `trigger_type`,
    ADD COLUMN `window_size` int NOT NULL DEFAULT 0 COMMENT '压缩保留窗口条数快照' AFTER `trigger_value`;

UPDATE `ai_context_snapshot`
SET `compaction_mode` = 'MODEL_SUMMARY'
WHERE `summary_content` <> '' AND `compaction_mode` = 'WINDOW';

ALTER TABLE `ai_agent`
    ADD COLUMN `compaction_config` text NOT NULL DEFAULT ('{}') COMMENT '智能体上下文压缩配置JSON' AFTER `suggested_questions`;

ALTER TABLE `ai_model`
    ADD COLUMN `context_window_tokens` int NOT NULL DEFAULT 262144 COMMENT '模型最大上下文token数' AFTER `max_tokens`;

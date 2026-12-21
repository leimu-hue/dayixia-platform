-- 多实例时间标记治理（SQLite 方言）：与 MySQL V5 字段集合语义对齐
-- SQLite 的 ADD COLUMN 仅支持常量默认值，时间列使用固定占位值；真实时间由应用写入
ALTER TABLE sys_user
    ADD COLUMN auth_version INTEGER NOT NULL DEFAULT 0; -- 账号令牌版本，初始0

ALTER TABLE ai_project
    ADD COLUMN init_claim_token TEXT NOT NULL DEFAULT ''; -- 导入任务当前领取凭证，空串未领取
ALTER TABLE ai_project
    ADD COLUMN init_claim_expires_at TEXT NOT NULL DEFAULT '1970-01-01 00:00:00'; -- 导入领取租约到期时间
ALTER TABLE ai_project
    ADD COLUMN data_purge_claim_token TEXT NOT NULL DEFAULT ''; -- 目录清理当前领取凭证，空串未领取
ALTER TABLE ai_project
    ADD COLUMN data_purge_claim_expires_at TEXT NOT NULL DEFAULT '1970-01-01 00:00:00'; -- 目录清理领取租约到期时间

ALTER TABLE ai_session
    ADD COLUMN generating_token TEXT NOT NULL DEFAULT ''; -- 当前生成持有者凭证，空串未持有

ALTER TABLE file_resource
    ADD COLUMN cleanup_claim_token TEXT NOT NULL DEFAULT ''; -- 清理任务当前领取凭证，空串未领取
ALTER TABLE file_resource
    ADD COLUMN cleanup_claim_expires_at TEXT NOT NULL DEFAULT '1970-01-01 00:00:00'; -- 清理任务领取租约到期时间

ALTER TABLE ai_skill_import_batch
    ADD COLUMN prepare_expires_at TEXT NOT NULL DEFAULT '1970-01-01 00:00:00'; -- 准备阶段到期时间
ALTER TABLE ai_skill_import_batch
    ADD COLUMN cleanup_claim_token TEXT NOT NULL DEFAULT ''; -- 终态清理当前领取凭证，空串未领取
ALTER TABLE ai_skill_import_batch
    ADD COLUMN cleanup_claim_expires_at TEXT NOT NULL DEFAULT '1970-01-01 00:00:00'; -- 终态清理领取租约到期时间

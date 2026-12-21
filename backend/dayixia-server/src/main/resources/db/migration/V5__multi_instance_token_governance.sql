-- 多实例时间标记治理：新增持有者凭证、任务领取租约、准备到期时间与账号令牌版本
-- 仅新增非空默认列，不修改历史脚本与既有列定义
ALTER TABLE `sys_user`
    ADD COLUMN `auth_version` bigint unsigned NOT NULL DEFAULT 0
        COMMENT '账号令牌版本；用户级撤销时原子递增，访问令牌校验比较版本' AFTER `last_login_time`;

ALTER TABLE `ai_project`
    ADD COLUMN `init_claim_token` char(36) NOT NULL DEFAULT ''
        COMMENT '导入任务当前领取凭证；空串表示未领取' AFTER `init_attempts`,
    ADD COLUMN `init_claim_expires_at` datetime NOT NULL DEFAULT '1970-01-01 00:00:00'
        COMMENT '导入任务领取租约到期时间；无凭证时忽略' AFTER `init_claim_token`,
    ADD COLUMN `data_purge_claim_token` char(36) NOT NULL DEFAULT ''
        COMMENT '目录清理当前领取凭证；空串表示未领取' AFTER `data_purge_error`,
    ADD COLUMN `data_purge_claim_expires_at` datetime NOT NULL DEFAULT '1970-01-01 00:00:00'
        COMMENT '目录清理领取租约到期时间；无凭证时忽略' AFTER `data_purge_claim_token`;

ALTER TABLE `ai_session`
    ADD COLUMN `generating_token` char(36) NOT NULL DEFAULT ''
        COMMENT '当前生成持有者请求凭证；空串表示未持有' AFTER `generating_since`;

ALTER TABLE `file_resource`
    ADD COLUMN `cleanup_claim_token` char(36) NOT NULL DEFAULT ''
        COMMENT '清理任务当前领取凭证；空串表示未领取' AFTER `last_error`,
    ADD COLUMN `cleanup_claim_expires_at` datetime NOT NULL DEFAULT '1970-01-01 00:00:00'
        COMMENT '清理任务领取租约到期时间；无凭证时忽略' AFTER `cleanup_claim_token`;

ALTER TABLE `ai_skill_import_batch`
    ADD COLUMN `prepare_expires_at` datetime NOT NULL DEFAULT '1970-01-01 00:00:00'
        COMMENT '准备阶段到期时间；创建时按准备超时阈值计算写入' AFTER `expires_at`,
    ADD COLUMN `cleanup_claim_token` char(36) NOT NULL DEFAULT ''
        COMMENT '终态清理当前领取凭证；空串表示未领取' AFTER `prepare_expires_at`,
    ADD COLUMN `cleanup_claim_expires_at` datetime NOT NULL DEFAULT '1970-01-01 00:00:00'
        COMMENT '终态清理领取租约到期时间；无凭证时忽略' AFTER `cleanup_claim_token`;

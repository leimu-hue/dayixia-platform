-- 项目入口渠道：创建时确定，存量项目统一回填为平台内置渠道账号
ALTER TABLE `ai_project`
    ADD COLUMN `channel_account_id` bigint unsigned NOT NULL DEFAULT 0
        COMMENT '入口渠道账号ID，创建时确定后不可修改'
        AFTER `workspace_id`;

UPDATE `ai_project` p
    JOIN `ai_channel_account` a
        ON a.`channel_type` = 'PLATFORM'
       AND a.`account_key` = 'platform-default'
       AND a.`is_deleted` = 0
SET p.`channel_account_id` = a.`id`
WHERE p.`channel_account_id` = 0;

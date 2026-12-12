-- 渠道管理（版本 6）：渠道账号表与平台种子
-- active_account_key 只承载「未删除记录的条件唯一」；删除后生成列为 NULL，账号标识可重新使用

CREATE TABLE IF NOT EXISTS `ai_channel_account`
(
    `id`                 bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `channel_type`       varchar(32)     NOT NULL DEFAULT '' COMMENT '渠道类型：PLATFORM、QQ，后续可扩展',
    `account_key`        varchar(128)    NOT NULL DEFAULT '' COMMENT '渠道内账号标识；平台固定platform-default',
    `display_name`       varchar(128)    NOT NULL DEFAULT '' COMMENT '展示名称',
    `status`             tinyint         NOT NULL DEFAULT 1 COMMENT '状态：0-停用，1-启用',
    `credential_cipher`  text            NOT NULL COMMENT '渠道凭证密文；平台账号为空',
    `ext_params`         text            NOT NULL COMMENT '渠道扩展参数JSON',
    `sort`               int             NOT NULL DEFAULT 0 COMMENT '展示排序，升序',
    `create_time`        datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`        datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id`     bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id`     bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`         tinyint         NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    `active_account_key` varchar(128) GENERATED ALWAYS AS (IF(`is_deleted` = 0, `account_key`, NULL)) STORED COMMENT '未删除记录的账号标识，用于条件唯一',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ai_channel_account_active_key` (`channel_type`, `active_account_key`),
    KEY `idx_ai_channel_account_type_status` (`channel_type`, `status`, `is_deleted`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT ='AI 渠道账号表';

INSERT INTO `ai_channel_account`
(`channel_type`, `account_key`, `display_name`, `status`, `credential_cipher`, `ext_params`, `sort`)
SELECT 'PLATFORM', 'platform-default', '平台用户端', 1, '', '{}', 0
WHERE NOT EXISTS (SELECT 1
                  FROM `ai_channel_account`
                  WHERE `channel_type` = 'PLATFORM'
                    AND `account_key` = 'platform-default'
                    AND `is_deleted` = 0);

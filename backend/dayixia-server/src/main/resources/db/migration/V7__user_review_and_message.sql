-- 用户审核状态机：状态列默认值调整为待审核，新增驳回原因
ALTER TABLE `sys_user`
    MODIFY COLUMN `status` tinyint NOT NULL DEFAULT 2 COMMENT '状态：0-禁用，1-正常，2-待审核，3-已驳回',
    ADD COLUMN `reject_reason` varchar(255) NOT NULL DEFAULT '' COMMENT '驳回原因，改判通过后清空' AFTER `status`;

-- 平台消息表：一行表示一个收件用户 × 一个渠道
CREATE TABLE `sys_message`
(
    `id`                  bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `user_id`             bigint unsigned NOT NULL DEFAULT 0 COMMENT '收件用户ID',
    `channel`             varchar(20)     NOT NULL DEFAULT 'PLATFORM' COMMENT '发送渠道：PLATFORM-平台消息，EMAIL-邮件（预留）',
    `biz_type`            varchar(32)     NOT NULL DEFAULT '' COMMENT '业务类型：USER_REVIEW_PENDING-待审核通知，USER_APPROVED-审核通过通知',
    `biz_id`              bigint unsigned NOT NULL DEFAULT 0 COMMENT '业务关联ID（被审核用户ID）',
    `title`               varchar(128)    NOT NULL DEFAULT '' COMMENT '消息标题',
    `content`             varchar(512)    NOT NULL DEFAULT '' COMMENT '消息正文',
    `read_time`           datetime        NOT NULL DEFAULT '1970-01-01 00:00:00' COMMENT '已读时间；1970-01-01 00:00:00 表示未读',
    `send_status`         tinyint         NOT NULL DEFAULT 0 COMMENT '发送状态：0-待发送，1-已发送，2-发送失败',
    `send_time`           datetime        NOT NULL DEFAULT '1970-01-01 00:00:00' COMMENT '发送时间；1970-01-01 00:00:00 表示尚未发送',
    `create_time`         datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`         datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id`      bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id`      bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`          tinyint         NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    PRIMARY KEY (`id`),
    KEY `idx_sys_message_user_channel_read` (`user_id`, `channel`, `read_time`),
    KEY `idx_sys_message_biz` (`channel`, `biz_type`, `biz_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '平台消息表';

-- 令牌治理：登录刷新令牌表（详见 docs/hld/令牌治理-后端/04-数据库设计.md）
-- 只保存令牌摘要，不保存明文；清理走物理删除，is_deleted 恒为 0
CREATE TABLE IF NOT EXISTS `sys_auth_token`
(
    `id`
    bigint
    unsigned
    NOT
    NULL
    AUTO_INCREMENT
    COMMENT
    '主键ID',
    `user_id`
    bigint
    unsigned
    NOT
    NULL
    DEFAULT
    0
    COMMENT
    '所属用户ID',
    `token_hash`
    char
(
    64
) NOT NULL DEFAULT '' COMMENT '刷新令牌SHA-256摘要（64位小写十六进制）',
    `family_id` char
(
    36
) NOT NULL DEFAULT '' COMMENT '轮换族标识（UUIDv4）',
    `status` tinyint NOT NULL DEFAULT 1 COMMENT '状态：0-已作废，1-有效',
    `revoke_reason` varchar
(
    32
) NOT NULL DEFAULT '' COMMENT '作废原因：ROTATE/LOGOUT/REUSE/EXPIRED/PASSWORD_CHANGED/DISABLED，空串表示未作废',
    `client_ip` varchar
(
    45
) NOT NULL DEFAULT '' COMMENT '签发客户端IP',
    `user_agent` varchar
(
    255
) NOT NULL DEFAULT '' COMMENT '签发客户端标识',
    `expire_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '过期时间',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    PRIMARY KEY
(
    `id`
),
    UNIQUE KEY `uk_sys_auth_token_token_hash`
(
    `token_hash`
),
    KEY `idx_sys_auth_token_family_id`
(
    `family_id`
),
    KEY `idx_sys_auth_token_user_status`
(
    `user_id`,
    `status`
),
    KEY `idx_sys_auth_token_expire_time`
(
    `expire_time`
)
    ) ENGINE = InnoDB
    DEFAULT CHARSET = utf8mb4
    COLLATE = utf8mb4_unicode_ci COMMENT ='登录刷新令牌表';

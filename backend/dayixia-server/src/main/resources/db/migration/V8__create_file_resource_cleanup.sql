CREATE TABLE `file_resource_cleanup`
(
    `id`               bigint unsigned NOT NULL AUTO_INCREMENT,
    `resource_ref`     varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL,
    `store_type`       varchar(16) NOT NULL DEFAULT 'LOCAL',
    `reason`           varchar(32) NOT NULL DEFAULT 'OTHER',
    `status`           varchar(16) NOT NULL DEFAULT 'PENDING',
    `attempts`         int NOT NULL DEFAULT 0,
    `next_attempt_at`  datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `last_error`       varchar(255) NOT NULL DEFAULT '',
    `create_time`      datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time`      datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `create_user_id`   bigint unsigned NOT NULL DEFAULT 0,
    `update_user_id`   bigint unsigned NOT NULL DEFAULT 0,
    `is_deleted`       tinyint NOT NULL DEFAULT 0,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_file_resource_cleanup_store_type_resource_ref` (`store_type`, `resource_ref`),
    KEY `idx_file_resource_cleanup_status_next_attempt_at` (`status`, `next_attempt_at`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '通用文件资源异步清理任务';

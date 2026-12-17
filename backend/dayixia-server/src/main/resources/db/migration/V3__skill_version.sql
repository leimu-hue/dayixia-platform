CREATE TABLE `ai_skill_version`
(
    `id`                   bigint unsigned NOT NULL AUTO_INCREMENT,
    `skill_id`             bigint unsigned NOT NULL DEFAULT 0,
    `revision`             int           NOT NULL DEFAULT 0,
    `resource_id`          bigint unsigned NOT NULL DEFAULT 0,
    `package_digest`       char(64)      NOT NULL DEFAULT '',
    `description_snapshot` varchar(1024) NOT NULL DEFAULT '',
    `when_to_use_snapshot` varchar(2048) NOT NULL DEFAULT '',
    `metadata_snapshot`    json          NOT NULL DEFAULT (JSON_OBJECT()),
    `entry_size`           int           NOT NULL DEFAULT 0,
    `entry_sha256`         char(64)      NOT NULL DEFAULT '',
    `file_count`           int           NOT NULL DEFAULT 0,
    `total_size`           int           NOT NULL DEFAULT 0,
    `source_type`          varchar(16)   NOT NULL DEFAULT 'UPLOAD',
    `source_url`           varchar(512)  NOT NULL DEFAULT '',
    `source_ref`           varchar(128)  NOT NULL DEFAULT '',
    `source_path`          varchar(255)  NOT NULL DEFAULT '',
    `publish_status`       varchar(16)   NOT NULL DEFAULT 'PUBLISHED',
    `base_version_id`      bigint unsigned NOT NULL DEFAULT 0,
    `published_time`       datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `published_user_id`    bigint unsigned NOT NULL DEFAULT 0,
    `publish_note`         varchar(255)  NOT NULL DEFAULT '',
    `create_time`          datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time`          datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `create_user_id`       bigint unsigned NOT NULL DEFAULT 0,
    `update_user_id`       bigint unsigned NOT NULL DEFAULT 0,
    `is_deleted`           tinyint       NOT NULL DEFAULT 0,
    `active_revision`      int GENERATED ALWAYS AS (IF(`is_deleted` = 0, `revision`, NULL)) STORED,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ai_skill_version_skill_active_revision` (`skill_id`, `active_revision`),
    UNIQUE KEY `uk_ai_skill_version_resource` (`resource_id`),
    KEY                    `idx_ai_skill_version_skill_revision` (`skill_id`, `revision`),
    KEY                    `idx_ai_skill_version_skill_status_deleted_revision` (`skill_id`, `publish_status`, `is_deleted`, `revision`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

ALTER TABLE `ai_skill`
    ADD COLUMN `current_version_id` bigint unsigned NOT NULL DEFAULT 0,
DROP INDEX `uk_ai_skill_resource_id`;

ALTER TABLE `ai_skill_file`
    ADD COLUMN `version_id` bigint unsigned NOT NULL DEFAULT 0,
DROP INDEX `uk_ai_skill_file_skill_path`;

INSERT INTO `ai_skill_version` (`skill_id`, `revision`, `resource_id`, `package_digest`,
                                `description_snapshot`, `when_to_use_snapshot`, `metadata_snapshot`,
                                `entry_size`, `entry_sha256`, `file_count`, `total_size`,
                                `source_type`, `source_url`, `source_ref`, `source_path`,
                                `publish_status`, `base_version_id`, `published_time`, `published_user_id`,
                                `publish_note`, `create_time`, `update_time`, `create_user_id`, `update_user_id`,
                                `is_deleted`)
SELECT s.`id`,
       s.`revision`,
       s.`resource_id`,
       s.`package_digest`,
       s.`description`,
       s.`when_to_use`,
       s.`metadata`,
       s.`entry_size`,
       s.`entry_sha256`,
       s.`file_count`,
       s.`total_size`,
       s.`source_type`,
       s.`source_url`,
       s.`source_ref`,
       s.`source_path`,
       'PUBLISHED',
       0,
       s.`create_time`,
       s.`create_user_id`,
       '',
       s.`create_time`,
       s.`update_time`,
       s.`create_user_id`,
       s.`update_user_id`,
       0
FROM `ai_skill` s
WHERE s.`is_deleted` = 0;

UPDATE `ai_skill` s
    JOIN `ai_skill_version` v
ON v.`skill_id` = s.`id` AND v.`revision` = s.`revision`
    SET s.`current_version_id` = v.`id`
WHERE s.`is_deleted` = 0;

UPDATE `ai_skill_file` f
    JOIN `ai_skill_version` v
ON v.`skill_id` = f.`skill_id`
    SET f.`version_id` = v.`id`;

DELETE
FROM `ai_skill_file`
WHERE `version_id` = 0;

ALTER TABLE `ai_skill_file`
    ADD UNIQUE KEY `uk_ai_skill_file_version_path` (`version_id`, `path`),
    ADD KEY `idx_ai_skill_file_skill_id` (`skill_id`);

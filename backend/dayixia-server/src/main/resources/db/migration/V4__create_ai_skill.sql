-- 技能管理：技能表与技能资源表（详见 docs/hld/技能管理-后端/04-数据库设计.md）
-- 只保存元数据与文件索引：SKILL.md 正文与资源内容在技能文件存储中，按 storage_key 读取
-- active_name 生成列只承载「未删除记录名称唯一」：删除后置 NULL，名称立即可复用
CREATE TABLE IF NOT EXISTS `ai_skill`
(
    `id`             bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `name`           varchar(64)   NOT NULL DEFAULT '' COMMENT '技能名称，kebab-case，未删除记录内唯一',
    `description`    varchar(1024) NOT NULL DEFAULT '' COMMENT '路由描述，目录渲染时按配置截断',
    `when_to_use`    varchar(2048) NOT NULL DEFAULT '' COMMENT '使用提示，仅管理台展示',
    `metadata`       json          NOT NULL DEFAULT (JSON_OBJECT()) COMMENT 'frontmatter 元数据，JSON 对象',
    `status`         tinyint       NOT NULL DEFAULT 1 COMMENT '状态：0-停用，1-启用',
    `sort`           int           NOT NULL DEFAULT 0 COMMENT '排序值，0-9999，升序',
    `source_type`    varchar(16)   NOT NULL DEFAULT 'UPLOAD' COMMENT '来源：UPLOAD/GITHUB/URL',
    `source_url`     varchar(512)  NOT NULL DEFAULT '' COMMENT '来源地址（不含查询串）',
    `source_ref`     varchar(128)  NOT NULL DEFAULT '' COMMENT '实际分支/标签/提交，供重新同步',
    `source_path`    varchar(255)  NOT NULL DEFAULT '' COMMENT '仓库内子路径',
    `package_digest` char(64)      NOT NULL DEFAULT '' COMMENT '包摘要 SHA-256',
    `storage_key`    varchar(255)  NOT NULL DEFAULT '' COMMENT '技能文件目录键，不对外暴露',
    `entry_size`     int           NOT NULL DEFAULT 0 COMMENT 'SKILL.md 的 UTF-8 字节数',
    `entry_sha256`   char(64)      NOT NULL DEFAULT '' COMMENT 'SKILL.md 内容摘要',
    `file_count`     int           NOT NULL DEFAULT 0 COMMENT '资源文件数（不含 SKILL.md）',
    `total_size`     int           NOT NULL DEFAULT 0 COMMENT '入口与资源总字节数',
    `revision`       int           NOT NULL DEFAULT 1 COMMENT '覆盖导入版本号',
    `create_time`    datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`    datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`     tinyint       NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    `active_name`    varchar(64) GENERATED ALWAYS AS (IF(`is_deleted` = 0, `name`, NULL)) STORED COMMENT '未删除记录的名称，用于条件唯一',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ai_skill_active_name` (`active_name`),
    UNIQUE KEY `uk_ai_skill_storage_key` (`storage_key`),
    KEY `idx_ai_skill_status_sort` (`status`, `sort`, `name`),
    KEY `idx_ai_skill_source_type` (`source_type`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 技能表';

-- 技能管理：技能资源表
-- 资源行是技能包快照，覆盖导入时物理替换；path 用 utf8mb4_bin 与文件系统大小写敏感保持一致
CREATE TABLE IF NOT EXISTS `ai_skill_file`
(
    `id`             bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `skill_id`       bigint unsigned NOT NULL DEFAULT 0 COMMENT '所属技能ID',
    `path`           varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '相对技能根的路径，/ 分隔，区分大小写',
    `size`           int           NOT NULL DEFAULT 0 COMMENT 'UTF-8 字节数',
    `sha256`         char(64)      NOT NULL DEFAULT '' COMMENT '内容摘要',
    `create_time`    datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`    datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`     tinyint       NOT NULL DEFAULT 0 COMMENT '软删除标记；资源行固定为0',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ai_skill_file_skill_path` (`skill_id`, `path`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 技能资源表';

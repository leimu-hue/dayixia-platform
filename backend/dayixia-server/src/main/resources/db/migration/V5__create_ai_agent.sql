-- 智能体渠道绑定底座（版本 5）：智能体主表、模型关系表、渠道绑定表
-- 权威定义见 docs/hld/智能体管理-后端/04-数据库设计.md
-- 渠道账号表 ai_channel_account 由渠道管理模块 V6 创建，本脚本不建
-- 本期渠道绑定只用 ai_agent / ai_agent_model / ai_agent_binding；技能 / 工具关系表一并建齐，供智能体专题补齐代码
-- active_name / active_model_id / active_default / active_channel_account_id
-- 只承载「未删除记录的条件唯一」；删除后生成列为 NULL，名称、绑定关系立即释放

CREATE TABLE IF NOT EXISTS `ai_agent`
(
    `id`                  bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `name`                varchar(64)     NOT NULL DEFAULT '' COMMENT '智能体名称，未删除记录内唯一',
    `description`         varchar(512)    NOT NULL DEFAULT '' COMMENT '简介',
    `icon`                varchar(64)     NOT NULL DEFAULT '' COMMENT '图标key或emoji，不存上传文件',
    `system_prompt`       text            NOT NULL COMMENT '系统提示词，UTF-8不超过16KB',
    `welcome_message`     varchar(2048)   NOT NULL DEFAULT '' COMMENT '欢迎语',
    `suggested_questions` text            NOT NULL COMMENT '推荐问题JSON数组，最多6条',
    `status`              tinyint         NOT NULL DEFAULT 1 COMMENT '状态：0-停用，1-启用',
    `sort`                int             NOT NULL DEFAULT 0 COMMENT '排序值，0-9999，升序',
    `create_time`         datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`         datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id`      bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id`      bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`          tinyint         NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    `active_name`         varchar(64) GENERATED ALWAYS AS (IF(`is_deleted` = 0, `name`, NULL)) STORED COMMENT '未删除记录名称，用于条件唯一',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ai_agent_active_name` (`active_name`),
    KEY `idx_ai_agent_status_sort` (`status`, `sort`, `name`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT ='AI 智能体表';

CREATE TABLE IF NOT EXISTS `ai_agent_model`
(
    `id`               bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `agent_id`         bigint unsigned NOT NULL DEFAULT 0 COMMENT '智能体ID',
    `model_id`         bigint unsigned NOT NULL DEFAULT 0 COMMENT '模型ID',
    `is_default`       tinyint         NOT NULL DEFAULT 0 COMMENT '是否默认模型：0-否，1-是',
    `sort`             int             NOT NULL DEFAULT 0 COMMENT '展示顺序，升序',
    `create_time`      datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`      datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id`   bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id`   bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`       tinyint         NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    `active_model_id`  bigint unsigned GENERATED ALWAYS AS (IF(`is_deleted` = 0, `model_id`, NULL)) STORED COMMENT '未删除记录的模型ID，用于条件唯一',
    `active_default`   tinyint GENERATED ALWAYS AS (IF(`is_deleted` = 0 AND `is_default` = 1, 1, NULL)) STORED COMMENT '未删除且默认模型时的唯一键',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ai_agent_model_agent_active_model` (`agent_id`, `active_model_id`),
    UNIQUE KEY `uk_ai_agent_model_agent_active_default` (`agent_id`, `active_default`),
    KEY `idx_ai_agent_model_agent_id` (`agent_id`, `is_deleted`, `sort`),
    KEY `idx_ai_agent_model_model_id` (`model_id`, `is_deleted`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT ='AI 智能体模型关系表';

CREATE TABLE IF NOT EXISTS `ai_agent_skill`
(
    `id`               bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `agent_id`         bigint unsigned NOT NULL DEFAULT 0 COMMENT '智能体ID',
    `skill_id`         bigint unsigned NOT NULL DEFAULT 0 COMMENT '技能ID',
    `skill_name`       varchar(64)     NOT NULL DEFAULT '' COMMENT '挂载时的技能名称快照',
    `create_time`      datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`      datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id`   bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id`   bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`       tinyint         NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    `active_skill_id`  bigint unsigned GENERATED ALWAYS AS (IF(`is_deleted` = 0, `skill_id`, NULL)) STORED COMMENT '未删除记录的技能ID，用于条件唯一',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ai_agent_skill_agent_active_skill` (`agent_id`, `active_skill_id`),
    KEY `idx_ai_agent_skill_agent_id` (`agent_id`, `is_deleted`),
    KEY `idx_ai_agent_skill_skill_id` (`skill_id`, `is_deleted`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT ='AI 智能体技能关系表';

CREATE TABLE IF NOT EXISTS `ai_agent_tool`
(
    `id`               bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `agent_id`         bigint unsigned NOT NULL DEFAULT 0 COMMENT '智能体ID',
    `tool_key`         varchar(32)     NOT NULL DEFAULT '' COMMENT '工具key，如READ_FILE',
    `create_time`      datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`      datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id`   bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id`   bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`       tinyint         NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    `active_tool_key`  varchar(32) GENERATED ALWAYS AS (IF(`is_deleted` = 0, `tool_key`, NULL)) STORED COMMENT '未删除记录的工具key，用于条件唯一',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ai_agent_tool_agent_active_key` (`agent_id`, `active_tool_key`),
    KEY `idx_ai_agent_tool_agent_id` (`agent_id`, `is_deleted`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT ='AI 智能体工具关系表';

CREATE TABLE IF NOT EXISTS `ai_agent_binding`
(
    `id`                         bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `agent_id`                   bigint unsigned NOT NULL DEFAULT 0 COMMENT '智能体ID',
    `channel_account_id`         bigint unsigned NOT NULL DEFAULT 0 COMMENT '渠道账号ID',
    `create_time`                datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`                datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id`             bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id`             bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`                 tinyint         NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    `active_channel_account_id`  bigint unsigned GENERATED ALWAYS AS (IF(`is_deleted` = 0, `channel_account_id`, NULL)) STORED COMMENT '未删除记录的渠道账号ID，用于条件唯一',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ai_agent_binding_active_channel` (`active_channel_account_id`),
    KEY `idx_ai_agent_binding_agent_id` (`agent_id`, `is_deleted`),
    KEY `idx_ai_agent_binding_channel_account_id` (`channel_account_id`, `is_deleted`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT ='AI 智能体渠道绑定表';

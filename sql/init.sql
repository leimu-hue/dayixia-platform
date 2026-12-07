-- 搭一下 数据库初始化脚本
-- 建库：mysql -uroot -p < sql/init.sql

CREATE DATABASE IF NOT EXISTS dayixia
    DEFAULT CHARSET utf8mb4
    COLLATE utf8mb4_unicode_ci;

-- 后续章节的建表语句（统一包含 create_user_id / update_user_id / create_time / update_time / is_deleted 审计字段）在此追加

-- 用户模块：用户账号表（详见 docs/hld/用户模块-后端/04-数据库设计.md）
CREATE TABLE IF NOT EXISTS `sys_user`
(
    `id`              bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `username`        varchar(64)  NOT NULL DEFAULT '' COMMENT '用户名',
    `email`           varchar(128) NOT NULL DEFAULT '' COMMENT '邮箱',
    `password`        varchar(100) NOT NULL DEFAULT '' COMMENT '密码哈希（BCrypt）',
    `nickname`        varchar(64)  NOT NULL DEFAULT '' COMMENT '昵称',
    `avatar`          varchar(255) NOT NULL DEFAULT '' COMMENT '头像URL',
    `role`            varchar(20)  NOT NULL DEFAULT 'user' COMMENT '角色：user-普通用户，admin-管理员',
    `status`          tinyint      NOT NULL DEFAULT 1 COMMENT '状态：0-禁用，1-正常',
    `last_login_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近登录时间',
    `create_time`     datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`     datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id`  bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id`  bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`      tinyint      NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`),
    UNIQUE KEY `uk_email` (`email`),
    KEY `idx_status_create_time` (`status`, `create_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT ='用户账号表';

-- 初始化密码：admin123456
INSERT INTO sys_user (username, email, password, nickname, role, status)
VALUES ('admin01', 'admin01@example.com',
        '$2a$10$RRj69/OmNj8FRe/t6CibWeXq.E7JLaB.iyDcV/dpqqjz/wVhD0d.W',
        '管理员', 'admin', 1);

-- 模型配置管理：接入通道表（详见 docs/hld/模型配置管理-后端/04-数据库设计.md）
CREATE TABLE IF NOT EXISTS `ai_channel`
(
    `id`             bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `brand`          varchar(32)  NOT NULL DEFAULT '' COMMENT '厂商/品牌，仅用于展示分组',
    `name`           varchar(64)  NOT NULL DEFAULT '' COMMENT '接入通道名称，全局唯一',
    `protocol`       varchar(32)  NOT NULL DEFAULT 'OPENAI_COMPATIBLE' COMMENT '协议：OPENAI_COMPATIBLE-OpenAI兼容',
    `base_url`       varchar(255) NOT NULL DEFAULT '' COMMENT '接口基址，含版本路径，末尾无斜杠',
    `api_key_cipher` varchar(512) NOT NULL DEFAULT '' COMMENT 'API Key 密文（AES-256-GCM，Base64）',
    `ext_params`     json         NOT NULL DEFAULT (JSON_OBJECT()) COMMENT '连接/协议级扩展参数，JSON 对象',
    `status`         tinyint      NOT NULL DEFAULT 1 COMMENT '状态：0-停用，1-启用',
    `sort`           int          NOT NULL DEFAULT 0 COMMENT '排序值，升序',
    `create_time`    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`     tinyint      NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_name` (`name`),
    KEY `idx_brand_sort` (`brand`, `sort`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT ='AI 接入通道表';

-- 模型配置管理：模型表
CREATE TABLE IF NOT EXISTS `ai_model`
(
    `id`                bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `channel_id`        bigint unsigned NOT NULL DEFAULT 0 COMMENT '所属接入通道ID',
    `model_key`         varchar(64)  NOT NULL DEFAULT '' COMMENT '厂商模型标识',
    `display_name`      varchar(64)  NOT NULL DEFAULT '' COMMENT '模型展示名',
    `input_modalities`  varchar(64)  NOT NULL DEFAULT 'TEXT' COMMENT '输入模态，逗号分隔：TEXT/IMAGE/AUDIO/VIDEO',
    `output_modalities` varchar(64)  NOT NULL DEFAULT 'TEXT' COMMENT '输出模态，逗号分隔：TEXT/IMAGE/AUDIO/VIDEO',
    `temperature`       decimal(3,2) NOT NULL DEFAULT 1.00 COMMENT '温度，0.00-2.00',
    `max_tokens`        int          NOT NULL DEFAULT 0 COMMENT '最大输出长度，0-表示使用模型默认上限',
    `ext_params`        json         NOT NULL DEFAULT (JSON_OBJECT()) COMMENT '调用级扩展参数，JSON 对象',
    `is_default`        tinyint      NOT NULL DEFAULT 0 COMMENT '默认标记：0-否，1-是，全表至多一行为1',
    `status`            tinyint      NOT NULL DEFAULT 1 COMMENT '状态：0-停用，1-启用',
    `sort`              int          NOT NULL DEFAULT 0 COMMENT '排序值，升序',
    `create_time`       datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`       datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id`    bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id`    bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`        tinyint      NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_channel_model` (`channel_id`, `model_key`),
    KEY `idx_channel_status_sort` (`channel_id`, `status`, `sort`),
    KEY `idx_default` (`is_default`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT ='AI 模型表';
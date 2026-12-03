-- 搭一下 数据库初始化脚本
-- 建库：mysql -uroot -p < sql/init.sql

CREATE DATABASE IF NOT EXISTS dayixia
    DEFAULT CHARSET utf8mb4
    COLLATE utf8mb4_unicode_ci;

-- 后续章节的建表语句（统一包含 create_time / update_time / is_deleted 等审计字段）在此追加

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
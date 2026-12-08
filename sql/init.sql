-- 搭一下 数据库初始化脚本
-- 本脚本只负责建库；建表、种子数据与后续结构变更全部由迁移脚本承担
-- 执行：mysql -uroot -p < sql/init.sql
-- 建库后直接启动后端，应用会按 backend/dayixia-server/src/main/resources/db/migration/ 的版本脚本自动迁移

CREATE DATABASE IF NOT EXISTS dayixia
    DEFAULT CHARSET utf8mb4
    COLLATE utf8mb4_unicode_ci;

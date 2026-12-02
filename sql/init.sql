-- 搭一下 数据库初始化脚本
-- 建库：mysql -uroot -p < sql/init.sql

CREATE DATABASE IF NOT EXISTS dayixia
    DEFAULT CHARSET utf8mb4
    COLLATE utf8mb4_unicode_ci;

-- 后续章节的建表语句（统一包含 create_time / update_time / is_deleted 等审计字段）在此追加

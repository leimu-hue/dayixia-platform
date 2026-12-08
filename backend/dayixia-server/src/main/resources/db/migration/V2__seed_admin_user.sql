-- 种子数据（版本 2）：初始管理员账号
-- 幂等口径：依赖 sys_user.uk_sys_user_username 唯一索引，存在即跳过，重复执行不产生重复行
-- 默认口令：admin123456（BCrypt 哈希；部署环境可用 SEED_ADMIN_PASSWORD_HASH 注入替换）
-- 环境隔离：SEED_ADMIN_ENABLED=false 时不写入默认口令账号，生产部署使用该开关

INSERT
IGNORE INTO sys_user (username, email, password, nickname, role, status)
SELECT 'admin01',
       'admin01@example.com',
       '${seedAdminPasswordHash}',
       '管理员',
       'admin',
       1 WHERE '${seedAdminEnabled}' = 'true';

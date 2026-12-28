-- 集成测试用例间清理：按依赖逆序物理清空业务表
-- 保留项：flyway_schema_history（框架自管，清空会导致结构重复执行）
-- 保留项：种子管理员 admin01（见 V2__seed_admin_user.sql，管理端用例依赖其登录）
-- 物理删除而非逻辑删除：逻辑删除行仍占用唯一索引，会让后续用例的同名写入冲突
-- 新增表时必须在此追加清理语句，否则用例间数据污染
DELETE
FROM ai_session_skill;
DELETE
FROM ai_model_usage_event;
DELETE
FROM ai_context_snapshot;
DELETE
FROM ai_message;
DELETE
FROM ai_session;
DELETE
FROM ai_project;
DELETE
FROM ai_workspace;
DELETE
FROM ai_skill_file;
DELETE
FROM ai_skill_version;
DELETE
FROM ai_skill;
DELETE
FROM ai_skill_import_candidate;
DELETE
FROM ai_skill_import_batch;
DELETE
FROM ai_agent_binding;
DELETE
FROM ai_agent_skill;
DELETE
FROM ai_agent_tool;
DELETE
FROM ai_agent_model;
DELETE
FROM ai_agent;
DELETE
FROM file_resource;
DELETE
FROM ai_model;
DELETE
FROM ai_channel;
DELETE
FROM ai_channel_account;
-- 渠道账号清理后立即补回平台种子，保证后续用例始终有平台账号可绑定
INSERT INTO ai_channel_account
(channel_type, account_key, display_name, status, credential_cipher, ext_params, sort)
VALUES ('PLATFORM', 'platform-default', '平台用户端', 1, '', '{}', 0);
DELETE
FROM sys_auth_token;
DELETE
FROM sys_message;
DELETE
FROM sys_user
WHERE username <> 'admin01';

-- 口径与 MySQL 对齐：新增列为 INTEGER NOT NULL DEFAULT 0；存量项目回填平台内置渠道账号
ALTER TABLE ai_project
    ADD COLUMN channel_account_id INTEGER NOT NULL DEFAULT 0;

UPDATE ai_project
SET channel_account_id = (
    SELECT a.id
    FROM ai_channel_account a
    WHERE a.channel_type = 'PLATFORM'
      AND a.account_key = 'platform-default'
      AND a.is_deleted = 0
    ORDER BY a.id
    LIMIT 1
)
WHERE channel_account_id = 0
  AND EXISTS (
      SELECT 1
      FROM ai_channel_account a
      WHERE a.channel_type = 'PLATFORM'
        AND a.account_key = 'platform-default'
        AND a.is_deleted = 0
  );

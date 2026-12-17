-- 平台基线结构：仅适用于由 Flyway 初始化的新数据库

-- 用户模块：用户账号表
CREATE TABLE `sys_user`
(
    `id`                 bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `username`           varchar(64)  NOT NULL DEFAULT '' COMMENT '用户名',
    `email`              varchar(128) NOT NULL DEFAULT '' COMMENT '邮箱',
    `password`           varchar(100) NOT NULL DEFAULT '' COMMENT '密码哈希（BCrypt）',
    `nickname`           varchar(64)  NOT NULL DEFAULT '' COMMENT '昵称',
    `avatar_resource_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '头像资源ID',
    `role`               varchar(20)  NOT NULL DEFAULT 'user' COMMENT '角色：user-普通用户，admin-管理员',
    `status`             tinyint      NOT NULL DEFAULT 1 COMMENT '状态：0-禁用，1-正常',
    `last_login_time`    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近登录时间',
    `create_time`        datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`        datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id`     bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id`     bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`         tinyint      NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_user_username` (`username`),
    UNIQUE KEY `uk_sys_user_email` (`email`),
    KEY                  `idx_sys_user_status_create_time` (`status`, `create_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '用户账号表';

-- 模型配置管理：接入通道表
CREATE TABLE `ai_channel`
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
    UNIQUE KEY `uk_ai_channel_name` (`name`),
    KEY              `idx_ai_channel_brand_sort` (`brand`, `sort`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 接入通道表';

-- 模型配置管理：模型表
CREATE TABLE `ai_model`
(
    `id`                bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `channel_id`        bigint unsigned NOT NULL DEFAULT 0 COMMENT '所属接入通道ID',
    `model_key`         varchar(64)   NOT NULL DEFAULT '' COMMENT '厂商模型标识',
    `display_name`      varchar(64)   NOT NULL DEFAULT '' COMMENT '模型展示名',
    `input_modalities`  varchar(64)   NOT NULL DEFAULT 'TEXT' COMMENT '输入模态，逗号分隔：TEXT/IMAGE/AUDIO/VIDEO',
    `output_modalities` varchar(64)   NOT NULL DEFAULT 'TEXT' COMMENT '输出模态，逗号分隔：TEXT/IMAGE/AUDIO/VIDEO',
    `temperature`       decimal(3, 2) NOT NULL DEFAULT 1.00 COMMENT '温度，0.00-2.00',
    `max_tokens`        int           NOT NULL DEFAULT 0 COMMENT '最大输出长度，0-表示使用模型默认上限',
    `ext_params`        json          NOT NULL DEFAULT (JSON_OBJECT()) COMMENT '调用级扩展参数，JSON 对象',
    `is_default`        tinyint       NOT NULL DEFAULT 0 COMMENT '默认标记：0-否，1-是，全表至多一行为1',
    `status`            tinyint       NOT NULL DEFAULT 1 COMMENT '状态：0-停用，1-启用',
    `sort`              int           NOT NULL DEFAULT 0 COMMENT '排序值，升序',
    `create_time`       datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`       datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id`    bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id`    bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`        tinyint       NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ai_model_channel_model` (`channel_id`, `model_key`),
    KEY                 `idx_ai_model_channel_status_sort` (`channel_id`, `status`, `sort`),
    KEY                 `idx_ai_model_default` (`is_default`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 模型表';


-- 令牌治理：登录刷新令牌表（详见 docs/hld/令牌治理-后端/04-数据库设计.md）
-- 只保存令牌摘要，不保存明文；清理走物理删除，is_deleted 恒为 0
CREATE TABLE `sys_auth_token`
(
    `id`             bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `user_id`        bigint unsigned NOT NULL DEFAULT 0 COMMENT '所属用户ID',
    `token_hash`     char(64)     NOT NULL DEFAULT '' COMMENT '刷新令牌SHA-256摘要（64位小写十六进制）',
    `family_id`      char(36)     NOT NULL DEFAULT '' COMMENT '轮换族标识（UUIDv4）',
    `status`         tinyint      NOT NULL DEFAULT 1 COMMENT '状态：0-已作废，1-有效',
    `revoke_reason`  varchar(32)  NOT NULL DEFAULT '' COMMENT '作废原因：ROTATE/LOGOUT/REUSE/EXPIRED/PASSWORD_CHANGED/DISABLED，空串表示未作废',
    `client_ip`      varchar(45)  NOT NULL DEFAULT '' COMMENT '签发客户端IP',
    `user_agent`     varchar(255) NOT NULL DEFAULT '' COMMENT '签发客户端标识',
    `expire_time`    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '过期时间',
    `create_time`    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`     tinyint      NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sys_auth_token_token_hash` (`token_hash`),
    KEY              `idx_sys_auth_token_family_id` (`family_id`),
    KEY              `idx_sys_auth_token_user_status` (`user_id`, `status`),
    KEY              `idx_sys_auth_token_expire_time` (`expire_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '登录刷新令牌表';


-- 技能管理：技能表与技能资源表（详见 docs/hld/技能管理-后端/04-数据库设计.md）
-- 只保存元数据与文件索引：SKILL.md 正文与资源内容通过 resource_id 读取
-- active_name 生成列只承载「未删除记录名称唯一」：删除后置 NULL，名称立即可复用
CREATE TABLE `ai_skill`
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
    `resource_id`    bigint unsigned NOT NULL COMMENT '技能版本资源ID',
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
    UNIQUE KEY `uk_ai_skill_resource_id` (`resource_id`),
    KEY              `idx_ai_skill_status_sort` (`status`, `sort`, `name`),
    KEY              `idx_ai_skill_source_type` (`source_type`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 技能表';

-- 技能管理：技能资源表
-- 资源行是技能包快照，覆盖导入时物理替换；path 用 utf8mb4_bin 与文件系统大小写敏感保持一致
CREATE TABLE `ai_skill_file`
(
    `id`             bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `skill_id`       bigint unsigned NOT NULL DEFAULT 0 COMMENT '所属技能ID',
    `path`           varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '相对技能根的路径，/ 分隔，区分大小写',
    `size`           int                                                    NOT NULL DEFAULT 0 COMMENT 'UTF-8 字节数',
    `sha256`         char(64)                                               NOT NULL DEFAULT '' COMMENT '内容摘要',
    `create_time`    datetime                                               NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`    datetime                                               NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`     tinyint                                                NOT NULL DEFAULT 0 COMMENT '软删除标记；资源行固定为0',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ai_skill_file_skill_path` (`skill_id`, `path`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 技能资源表';


-- 智能体管理：智能体主表、模型关系表、技能关系表、工具关系表、渠道绑定表
-- 权威定义见 docs/hld/智能体管理-后端/04-数据库设计.md
-- active_name / active_model_id / active_default / active_skill_id / active_tool_key / active_channel_account_id
-- 只承载「未删除记录的条件唯一」；删除后生成列为 NULL，名称、绑定、挂载关系立即释放
-- 渠道账号表 ai_channel_account 在同脚本内创建，数据由渠道管理模块维护

CREATE TABLE IF NOT EXISTS `ai_agent`
(
    `id`
    bigint
    unsigned
    NOT
    NULL
    AUTO_INCREMENT
    COMMENT
    '主键ID',
    `name`
    varchar
(
    64
) NOT NULL DEFAULT '' COMMENT '智能体名称，未删除记录内唯一',
    `description` varchar
(
    512
) NOT NULL DEFAULT '' COMMENT '简介',
    `icon` varchar
(
    64
) NOT NULL DEFAULT '' COMMENT '图标key或emoji，不存上传文件',
    `system_prompt` text NOT NULL COMMENT '系统提示词，UTF-8不超过16KB',
    `welcome_message` varchar
(
    2048
) NOT NULL DEFAULT '' COMMENT '欢迎语',
    `suggested_questions` text NOT NULL COMMENT '推荐问题JSON数组，最多6条',
    `status` tinyint NOT NULL DEFAULT 1 COMMENT '状态：0-停用，1-启用',
    `sort` int NOT NULL DEFAULT 0 COMMENT '排序值，0-9999，升序',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    `active_name` varchar
(
    64
) GENERATED ALWAYS AS
(
    IF
(
    `is_deleted` =
    0,
    `name`,
    NULL
)) STORED COMMENT '未删除记录名称，用于条件唯一',
    PRIMARY KEY
(
    `id`
),
    UNIQUE KEY `uk_ai_agent_active_name`
(
    `active_name`
),
    KEY `idx_ai_agent_status_sort`
(
    `status`,
    `sort`,
    `name`
)
    ) ENGINE = InnoDB
    DEFAULT CHARSET = utf8mb4
    COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 智能体表';

CREATE TABLE IF NOT EXISTS `ai_agent_model`
(
    `id`
    bigint
    unsigned
    NOT
    NULL
    AUTO_INCREMENT
    COMMENT
    '主键ID',
    `agent_id`
    bigint
    unsigned
    NOT
    NULL
    DEFAULT
    0
    COMMENT
    '智能体ID',
    `model_id`
    bigint
    unsigned
    NOT
    NULL
    DEFAULT
    0
    COMMENT
    '模型ID',
    `is_default`
    tinyint
    NOT
    NULL
    DEFAULT
    0
    COMMENT
    '是否默认模型：0-否，1-是',
    `sort`
    int
    NOT
    NULL
    DEFAULT
    0
    COMMENT
    '展示顺序，升序',
    `create_time`
    datetime
    NOT
    NULL
    DEFAULT
    CURRENT_TIMESTAMP
    COMMENT
    '创建时间',
    `update_time`
    datetime
    NOT
    NULL
    DEFAULT
    CURRENT_TIMESTAMP
    ON
    UPDATE
    CURRENT_TIMESTAMP
    COMMENT
    '更新时间',
    `create_user_id`
    bigint
    unsigned
    NOT
    NULL
    DEFAULT
    0
    COMMENT
    '创建人ID',
    `update_user_id`
    bigint
    unsigned
    NOT
    NULL
    DEFAULT
    0
    COMMENT
    '更新人ID',
    `is_deleted`
    tinyint
    NOT
    NULL
    DEFAULT
    0
    COMMENT
    '软删除标记：0-未删除，1-已删除',
    `active_model_id`
    bigint
    unsigned
    GENERATED
    ALWAYS AS (
    IF
(
    `is_deleted` =
    0,
    `model_id`,
    NULL
)) STORED COMMENT '未删除记录的模型ID，用于条件唯一',
    `active_default` tinyint GENERATED ALWAYS AS
(
    IF
(
    `is_deleted` =
    0
    AND
    `is_default` =
    1,
    1,
    NULL
)) STORED COMMENT '未删除且默认模型时的唯一键',
    PRIMARY KEY
(
    `id`
),
    UNIQUE KEY `uk_ai_agent_model_agent_active_model`
(
    `agent_id`,
    `active_model_id`
),
    UNIQUE KEY `uk_ai_agent_model_agent_active_default`
(
    `agent_id`,
    `active_default`
),
    KEY `idx_ai_agent_model_agent_id`
(
    `agent_id`,
    `is_deleted`,
    `sort`
),
    KEY `idx_ai_agent_model_model_id`
(
    `model_id`,
    `is_deleted`
)
    ) ENGINE = InnoDB
    DEFAULT CHARSET = utf8mb4
    COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 智能体模型关系表';

CREATE TABLE IF NOT EXISTS `ai_agent_skill`
(
    `id`
    bigint
    unsigned
    NOT
    NULL
    AUTO_INCREMENT
    COMMENT
    '主键ID',
    `agent_id`
    bigint
    unsigned
    NOT
    NULL
    DEFAULT
    0
    COMMENT
    '智能体ID',
    `skill_id`
    bigint
    unsigned
    NOT
    NULL
    DEFAULT
    0
    COMMENT
    '技能ID',
    `skill_name`
    varchar
(
    64
) NOT NULL DEFAULT '' COMMENT '挂载时的技能名称快照',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    `active_skill_id` bigint unsigned GENERATED ALWAYS AS
(
    IF
(
    `is_deleted` =
    0,
    `skill_id`,
    NULL
)) STORED COMMENT '未删除记录的技能ID，用于条件唯一',
    PRIMARY KEY
(
    `id`
),
    UNIQUE KEY `uk_ai_agent_skill_agent_active_skill`
(
    `agent_id`,
    `active_skill_id`
),
    KEY `idx_ai_agent_skill_agent_id`
(
    `agent_id`,
    `is_deleted`
),
    KEY `idx_ai_agent_skill_skill_id`
(
    `skill_id`,
    `is_deleted`
)
    ) ENGINE = InnoDB
    DEFAULT CHARSET = utf8mb4
    COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 智能体技能关系表';

CREATE TABLE IF NOT EXISTS `ai_agent_tool`
(
    `id`
    bigint
    unsigned
    NOT
    NULL
    AUTO_INCREMENT
    COMMENT
    '主键ID',
    `agent_id`
    bigint
    unsigned
    NOT
    NULL
    DEFAULT
    0
    COMMENT
    '智能体ID',
    `tool_key`
    varchar
(
    32
) NOT NULL DEFAULT '' COMMENT '工具key，如READ_FILE',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    `active_tool_key` varchar
(
    32
) GENERATED ALWAYS AS
(
    IF
(
    `is_deleted` =
    0,
    `tool_key`,
    NULL
)) STORED COMMENT '未删除记录的工具key，用于条件唯一',
    PRIMARY KEY
(
    `id`
),
    UNIQUE KEY `uk_ai_agent_tool_agent_active_key`
(
    `agent_id`,
    `active_tool_key`
),
    KEY `idx_ai_agent_tool_agent_id`
(
    `agent_id`,
    `is_deleted`
)
    ) ENGINE = InnoDB
    DEFAULT CHARSET = utf8mb4
    COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 智能体工具关系表';

CREATE TABLE IF NOT EXISTS `ai_agent_binding`
(
    `id`
    bigint
    unsigned
    NOT
    NULL
    AUTO_INCREMENT
    COMMENT
    '主键ID',
    `agent_id`
    bigint
    unsigned
    NOT
    NULL
    DEFAULT
    0
    COMMENT
    '智能体ID',
    `channel_account_id`
    bigint
    unsigned
    NOT
    NULL
    DEFAULT
    0
    COMMENT
    '渠道账号ID',
    `create_time`
    datetime
    NOT
    NULL
    DEFAULT
    CURRENT_TIMESTAMP
    COMMENT
    '创建时间',
    `update_time`
    datetime
    NOT
    NULL
    DEFAULT
    CURRENT_TIMESTAMP
    ON
    UPDATE
    CURRENT_TIMESTAMP
    COMMENT
    '更新时间',
    `create_user_id`
    bigint
    unsigned
    NOT
    NULL
    DEFAULT
    0
    COMMENT
    '创建人ID',
    `update_user_id`
    bigint
    unsigned
    NOT
    NULL
    DEFAULT
    0
    COMMENT
    '更新人ID',
    `is_deleted`
    tinyint
    NOT
    NULL
    DEFAULT
    0
    COMMENT
    '软删除标记：0-未删除，1-已删除',
    `active_channel_account_id`
    bigint
    unsigned
    GENERATED
    ALWAYS AS (
    IF
(
    `is_deleted` =
    0,
    `channel_account_id`,
    NULL
)) STORED COMMENT '未删除记录的渠道账号ID，用于条件唯一',
    PRIMARY KEY
(
    `id`
),
    UNIQUE KEY `uk_ai_agent_binding_active_channel`
(
    `active_channel_account_id`
),
    KEY `idx_ai_agent_binding_agent_id`
(
    `agent_id`,
    `is_deleted`
),
    KEY `idx_ai_agent_binding_channel_account_id`
(
    `channel_account_id`,
    `is_deleted`
)
    ) ENGINE = InnoDB
    DEFAULT CHARSET = utf8mb4
    COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 智能体渠道绑定表';


-- 渠道管理：渠道账号表与平台种子（详见 docs/hld/渠道管理-后端/04-数据库设计.md）
-- active_account_key 只承载「未删除记录的条件唯一」；删除后生成列为 NULL，账号标识可重新使用

CREATE TABLE IF NOT EXISTS `ai_channel_account`
(
    `id`
    bigint
    unsigned
    NOT
    NULL
    AUTO_INCREMENT
    COMMENT
    '主键ID',
    `channel_type`
    varchar
(
    32
) NOT NULL DEFAULT '' COMMENT '渠道类型：PLATFORM、QQ，后续可扩展',
    `account_key` varchar
(
    128
) NOT NULL DEFAULT '' COMMENT '渠道内账号标识；平台固定platform-default',
    `display_name` varchar
(
    128
) NOT NULL DEFAULT '' COMMENT '展示名称',
    `status` tinyint NOT NULL DEFAULT 1 COMMENT '状态：0-停用，1-启用',
    `credential_cipher` text NOT NULL COMMENT '渠道凭证密文；平台账号为空',
    `ext_params` text NOT NULL COMMENT '渠道扩展参数JSON',
    `sort` int NOT NULL DEFAULT 0 COMMENT '展示排序，升序',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted` tinyint NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    `active_account_key` varchar
(
    128
) GENERATED ALWAYS AS
(
    IF
(
    `is_deleted` =
    0,
    `account_key`,
    NULL
)) STORED COMMENT '未删除记录的账号标识，用于条件唯一',
    PRIMARY KEY
(
    `id`
),
    UNIQUE KEY `uk_ai_channel_account_active_key`
(
    `channel_type`,
    `active_account_key`
),
    KEY `idx_ai_channel_account_type_status`
(
    `channel_type`,
    `status`,
    `is_deleted`
)
    ) ENGINE = InnoDB
    DEFAULT CHARSET = utf8mb4
    COLLATE = utf8mb4_unicode_ci COMMENT = 'AI 渠道账号表';

INSERT INTO `ai_channel_account`
(`channel_type`, `account_key`, `display_name`, `status`, `credential_cipher`, `ext_params`, `sort`)
SELECT 'PLATFORM',
       'platform-default',
       '平台用户端',
       1,
       '',
       '{}',
       0 WHERE NOT EXISTS (SELECT 1
                  FROM `ai_channel_account`
                  WHERE `channel_type` = 'PLATFORM'
                    AND `account_key` = 'platform-default'
                    AND `is_deleted` = 0);


-- 技能导入与同步增强：暂存批次索引与候选索引
-- 暂存内容不属于正式技能库；清理成功后物理删除索引行，不引入「已清理」状态
-- 不存暂存目录绝对路径：目录由 batch_id 在暂存根下派生，外部不接受文件位置入参
CREATE TABLE `ai_skill_import_batch`
(
    `batch_id`            char(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin    NOT NULL COMMENT '批次标识，32位小写十六进制UUID',
    `purpose`             varchar(16)                                           NOT NULL DEFAULT 'IMPORT' COMMENT '用途：IMPORT-管理员导入，RESYNC-重新同步一次性批次',
    `status`              varchar(16)                                           NOT NULL DEFAULT 'PREPARING' COMMENT '状态：PREPARING/SELECTABLE/PARTIAL/COMMITTED/EXPIRED/ABANDONED/FAILED',
    `source_type`         varchar(16)                                           NOT NULL DEFAULT 'UPLOAD' COMMENT '来源：UPLOAD/GITHUB/URL',
    `source_url`          varchar(512)                                          NOT NULL DEFAULT '' COMMENT '归一化来源地址（不含查询串）；上传为空串',
    `source_ref`          varchar(128)                                          NOT NULL DEFAULT '' COMMENT '实际分支/标签/提交；上传与直链为空串',
    `scan_root`           varchar(255)                                          NOT NULL DEFAULT '' COMMENT '批次级扫描根：GITHUB仓库内子目录/URL直链包内子目录；空串表示来源根',
    `source_file_name`    varchar(255)                                          NOT NULL DEFAULT '' COMMENT '上传来源原始文件名，basename清洗后不含路径；GITHUB/URL为空串',
    `package_resource_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '来源包资源ID',
    `active_slot`         varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '活跃槽位：owner:<用户ID>占用，released:<批次ID>或resync:<批次ID>不占槽',
    `archive_bytes`       bigint unsigned NOT NULL DEFAULT 0 COMMENT '来源包落盘字节数',
    `candidate_total`     int                                                   NOT NULL DEFAULT 0 COMMENT '候选技能总数（全量，不受单页上限影响）',
    `warnings`            json                                                  NOT NULL DEFAULT (JSON_ARRAY()) COMMENT '扫描级警告清单',
    `expires_at`          datetime                                              NOT NULL COMMENT '有效期截止时间，创建时按 ttl 计算写入',
    `create_time`         datetime                                              NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`         datetime                                              NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间，兼保留期起算点',
    `create_user_id`      bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID，兼批次归属隔离粒度',
    `update_user_id`      bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`          tinyint                                               NOT NULL DEFAULT 0 COMMENT '保留字段，固定0；暂存行物理删除',
    PRIMARY KEY (`batch_id`),
    UNIQUE KEY `uk_batch_active_slot` (`active_slot`),
    KEY                   `idx_batch_owner_status` (`create_user_id`, `status`),
    KEY                   `idx_batch_cleanup` (`status`, `expires_at`, `update_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '技能导入暂存批次表';

CREATE TABLE `ai_skill_import_candidate`
(
    `id`              bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `batch_id`        char(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin     NOT NULL DEFAULT '' COMMENT '所属批次标识',
    `root_path`       varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '技能根相对路径，/ 分隔，区分大小写；根级技能为空串',
    `source_path`     varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '来源内完整技能目录：剥包装后未裁剪扫描根；根级为空串；提交写入ai_skill.source_path供重新同步',
    `skill_name`      varchar(64)                                            NOT NULL DEFAULT '' COMMENT '说明文件解析出的技能名称；解析失败为空串',
    `file_count`      int                                                    NOT NULL DEFAULT 0 COMMENT '该技能目录内允许导入的非锚点文件数',
    `status`          varchar(16)                                            NOT NULL DEFAULT 'READY' COMMENT '候选状态：READY/INVALID',
    `message`         varchar(512)                                           NOT NULL DEFAULT '' COMMENT '候选状态技术说明；不承载国际化文案',
    `last_result`     varchar(16)                                            NOT NULL DEFAULT '' COMMENT '最近一次提交结果：空串/CREATED/UPDATED/UNCHANGED/CONFLICT/FAILED',
    `last_error_code` int                                                    NOT NULL DEFAULT 0 COMMENT '最近一次提交失败码；成功为0',
    `create_time`     datetime                                               NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`     datetime                                               NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id`  bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id`  bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`      tinyint                                                NOT NULL DEFAULT 0 COMMENT '保留字段，固定0；暂存行物理删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_candidate_batch_root` (`batch_id`, `root_path`),
    KEY               `idx_candidate_batch_id` (`batch_id`, `id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '技能导入暂存候选表';

-- 统一文件资源登记与回收状态
CREATE TABLE `file_resource`
(
    `id`              bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `relative_path`   varchar(200)                                           NOT NULL DEFAULT '' COMMENT '调用方相对位置',
    `store_type`      varchar(16)                                            NOT NULL DEFAULT 'LOCAL' COMMENT '存储类型',
    `storage_key`     varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '物理位置或对象键',
    `content_type`    varchar(128)                                           NOT NULL DEFAULT '' COMMENT '内容类型',
    `size_bytes`      bigint unsigned NOT NULL DEFAULT 0 COMMENT '内容字节数',
    `status`          varchar(16)                                            NOT NULL DEFAULT 'WRITING' COMMENT 'WRITING/ACTIVE/PENDING_DELETE/PURGED',
    `reason`          varchar(32)                                            NOT NULL DEFAULT 'OTHER' COMMENT '删除原因',
    `attempts`        int                                                    NOT NULL DEFAULT 0 COMMENT '清理尝试次数',
    `next_attempt_at` datetime                                               NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '下次清理时间',
    `last_error`      varchar(255)                                           NOT NULL DEFAULT '' COMMENT '最近一次失败类型',
    `create_time`     datetime                                               NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`     datetime                                               NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id`  bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id`  bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`      tinyint                                                NOT NULL DEFAULT 0 COMMENT '固定0，不承载资源状态',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_file_resource_store_key` (`store_type`, `storage_key`),
    KEY               `idx_file_resource_relative_path` (`relative_path`),
    KEY               `idx_file_resource_status_next_attempt_at` (`status`, `next_attempt_at`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '文件资源登记表';

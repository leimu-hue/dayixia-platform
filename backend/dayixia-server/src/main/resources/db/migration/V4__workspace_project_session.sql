-- 工作区：一人一个，懒创建
CREATE TABLE `ai_workspace`
(
    `id`                   bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `owner_user_id`        bigint unsigned NOT NULL DEFAULT 0 COMMENT '所属用户ID',
    `name`                 varchar(64)     NOT NULL DEFAULT '个人工作区' COMMENT '工作区名称',
    `create_time`          datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`          datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id`       bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id`       bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`           tinyint         NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    `active_owner_user_id` bigint unsigned GENERATED ALWAYS AS (IF(`is_deleted` = 0, `owner_user_id`, NULL)) STORED COMMENT '未删除记录的用户ID，用于唯一约束',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ai_workspace_owner` (`active_owner_user_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '用户工作区';

-- 项目：通用容器，不定义具体功能
CREATE TABLE `ai_project`
(
    `id`                  bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `workspace_id`        bigint unsigned NOT NULL DEFAULT 0 COMMENT '所属工作区ID',
    `name`                varchar(64)     NOT NULL DEFAULT '' COMMENT '项目名称，同一工作区未删除记录唯一',
    `description`         varchar(512)    NOT NULL DEFAULT '' COMMENT '项目描述',
    `init_source`         varchar(16)     NOT NULL DEFAULT 'BLANK' COMMENT '初始内容来源：BLANK/ZIP/GITHUB',
    `init_status`         varchar(16)     NOT NULL DEFAULT 'READY' COMMENT '初始内容状态：IMPORTING/READY/FAILED',
    `init_source_url`     varchar(512)    NOT NULL DEFAULT '' COMMENT '规范化后的GitHub仓库地址，仅GITHUB使用',
    `init_error_code`     int             NOT NULL DEFAULT 0 COMMENT '导入失败错误码，0-无',
    `init_error_detail`   varchar(255)    NOT NULL DEFAULT '' COMMENT '导入失败详情，仅日志与排障，不对外返回',
    `init_attempts`       int             NOT NULL DEFAULT 0 COMMENT '导入尝试次数',
    `data_purge_status`   varchar(16)     NOT NULL DEFAULT 'NONE' COMMENT '目录清理状态：NONE/PENDING/DONE/FAILED',
    `data_purge_attempts` int             NOT NULL DEFAULT 0 COMMENT '目录清理尝试次数',
    `data_purge_next_at`  datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '下次清理尝试时间；状态非PENDING/FAILED时忽略',
    `data_purge_error`    varchar(255)    NOT NULL DEFAULT '' COMMENT '目录清理失败详情，仅日志',
    `create_time`         datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`         datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id`      bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id`      bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`          tinyint         NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    `active_name`         varchar(64) GENERATED ALWAYS AS (IF(`is_deleted` = 0, `name`, NULL)) STORED COMMENT '未删除记录的名称，用于唯一约束',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ai_project_workspace_active_name` (`workspace_id`, `active_name`),
    KEY `idx_ai_project_workspace_update` (`workspace_id`, `is_deleted`, `update_time`),
    KEY `idx_ai_project_purge` (`data_purge_status`, `data_purge_next_at`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '用户项目';

-- 会话：同一项目至多一个 ACTIVE
CREATE TABLE `ai_session`
(
    `id`                 bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `project_id`         bigint unsigned NOT NULL DEFAULT 0 COMMENT '所属项目ID',
    `title`              varchar(100)    NOT NULL DEFAULT '新会话' COMMENT '会话标题',
    `status`             varchar(16)     NOT NULL DEFAULT 'ACTIVE' COMMENT '状态：ACTIVE/HISTORY',
    `channel_account_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建时的渠道账号ID，用于运行时解析智能体',
    `generating`         tinyint         NOT NULL DEFAULT 0 COMMENT '是否生成中：0-否，1-是',
    `generating_since`   datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近一次生成抢占时间；仅generating=1时有效',
    `active_context_snapshot_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '当前生效上下文快照ID；0表示无快照',
    `last_message_at`    datetime        NULL DEFAULT NULL COMMENT '最近消息时间',
    `create_time`        datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`        datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id`     bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id`     bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`         tinyint         NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    `active_project_id`  bigint unsigned GENERATED ALWAYS AS (IF(`is_deleted` = 0 AND `status` = 'ACTIVE', `project_id`, NULL)) STORED COMMENT '未删除且进行中的项目ID，用于唯一约束',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ai_session_active_project` (`active_project_id`),
    KEY `idx_ai_session_project_status_time` (`project_id`, `is_deleted`, `status`, `update_time`),
    KEY `idx_ai_session_generating` (`generating`, `generating_since`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '项目会话';

-- 消息：平台定义类型 USER_INPUT / MODEL_OUTPUT（可带 tool_calls）/ TOOL_RESULT / PLATFORM_NOTICE
CREATE TABLE `ai_message`
(
    `id`                bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `session_id`        bigint unsigned NOT NULL DEFAULT 0 COMMENT '所属会话ID',
    `message_type`      varchar(32)     NOT NULL DEFAULT 'USER_INPUT' COMMENT '平台消息类型：USER_INPUT/MODEL_OUTPUT/TOOL_RESULT/PLATFORM_NOTICE',
    `notice_type`       varchar(64)     NOT NULL DEFAULT 'NONE' COMMENT 'PLATFORM_NOTICE子类型；其他消息为NONE',
    `notice_data`       text            NOT NULL DEFAULT ('{}') COMMENT '平台通知结构化数据，JSON对象文本',
    `content`           mediumtext      NOT NULL DEFAULT ('') COMMENT '最终用户可见正文；MODEL_OUTPUT纯工具调用时为空串',
    `status`            varchar(16)     NOT NULL DEFAULT 'SUCCESS' COMMENT '状态：STREAMING/SUCCESS/FAILED',
    `content_version`   int             NOT NULL DEFAULT 0 COMMENT '流式内容快照版本；每次批量更新递增',
    `tool_calls`        text            NOT NULL DEFAULT ('[]') COMMENT 'MODEL_OUTPUT 的工具调用列表，JSON 数组；无调用为空数组',
    `tool_call_id`      varchar(64)     NOT NULL DEFAULT '' COMMENT 'TOOL_RESULT 对应的工具调用ID',
    `tool_name`         varchar(64)     NOT NULL DEFAULT '' COMMENT 'TOOL_RESULT 的工具名',
    `skill_id`          bigint unsigned NOT NULL DEFAULT 0 COMMENT '技能加载类工具结果对应的技能ID',
    `skill_version_id`  bigint unsigned NOT NULL DEFAULT 0 COMMENT '技能加载类工具结果对应的技能版本ID',
    `skill_name`        varchar(64)     NOT NULL DEFAULT '' COMMENT '技能名称快照',
    `skill_revision`    int             NOT NULL DEFAULT 0 COMMENT '技能版本号快照',
    `skill_digest`      char(64)        NOT NULL DEFAULT '' COMMENT '技能版本包摘要快照',
    `skill_path`        varchar(255)    NOT NULL DEFAULT '' COMMENT '技能资源读取工具结果的资源路径快照',
    `agent_id`          bigint unsigned NOT NULL DEFAULT 0 COMMENT '执行者智能体ID快照',
    `agent_name`        varchar(64)     NOT NULL DEFAULT '' COMMENT '执行者智能体名称快照',
    `model_id`          bigint unsigned NOT NULL DEFAULT 0 COMMENT '执行模型ID快照',
    `model_name`        varchar(128)    NOT NULL DEFAULT '' COMMENT '执行模型名称快照',
    `token_count`       int             NOT NULL DEFAULT 0 COMMENT '最终MODEL_OUTPUT的completion token数，取不到为0',
    `client_message_id` varchar(64)     NOT NULL DEFAULT '' COMMENT '客户端消息幂等键，仅 USER_INPUT 写入；其他类型为空串',
    `error_code`        int             NOT NULL DEFAULT 0 COMMENT '失败错误码，0-无',
    `error_message`     varchar(255)    NOT NULL DEFAULT '' COMMENT '失败摘要，仅日志与排障',
    `create_time`       datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`       datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id`    bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id`     bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`        tinyint         NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    `active_client_message_id` varchar(64) GENERATED ALWAYS AS (IF(`message_type` = 'USER_INPUT', `client_message_id`, NULL)) STORED COMMENT '仅用户输入消息的幂等键，用于条件唯一约束',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ai_message_client` (`session_id`, `active_client_message_id`),
    KEY `idx_ai_message_session_id` (`session_id`, `id`),
    KEY `idx_ai_message_skill_version` (`skill_version_id`, `message_type`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '会话消息';

-- 会话技能冻结：按需冻结与失效状态
CREATE TABLE `ai_session_skill`
(
    `id`                   bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `session_id`           bigint unsigned NOT NULL DEFAULT 0 COMMENT '所属会话ID',
    `skill_id`             bigint unsigned NOT NULL DEFAULT 0 COMMENT '被冻结技能ID',
    `version_id`           bigint unsigned NOT NULL DEFAULT 0 COMMENT '冻结的技能版本ID',
    `status`               varchar(16)     NOT NULL DEFAULT 'ACTIVE' COMMENT '冻结状态：ACTIVE/INVALIDATED',
    `invalid_reason`       varchar(32)     NOT NULL DEFAULT 'NONE' COMMENT '失效原因：NONE/SKILL_DISABLED/SKILL_DELETED/AGENT_UNMOUNTED/VERSION_EXPIRED',
    `description_snapshot` varchar(1024)   NOT NULL DEFAULT '' COMMENT '冻结时技能描述快照',
    `invalidated_time`     datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '失效时间；仅INVALIDATED时有效',
    `create_time`          datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`          datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id`       bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id`     bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`           tinyint         NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ai_session_skill_session_skill` (`session_id`, `skill_id`),
    KEY `idx_ai_session_skill_skill_status` (`skill_id`, `status`),
    KEY `idx_ai_session_skill_version_status` (`version_id`, `status`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = 'AI会话技能冻结表';

-- 上下文快照：版本不可覆盖，原始 ai_message 始终保留
CREATE TABLE `ai_context_snapshot`
(
    `id`                         bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '快照ID',
    `session_id`                 bigint unsigned NOT NULL DEFAULT 0 COMMENT '所属会话ID',
    `version_no`                 int             NOT NULL DEFAULT 1 COMMENT '会话内递增版本号',
    `covered_through_message_id` bigint unsigned NOT NULL DEFAULT 0 COMMENT '摘要覆盖的最后消息ID，位于完整回合边界',
    `summary_content`            mediumtext      NOT NULL DEFAULT ('') COMMENT '覆盖范围的完整上下文摘要',
    `model_id`                   bigint unsigned NOT NULL DEFAULT 0 COMMENT '摘要模型ID快照',
    `model_name`                 varchar(128)    NOT NULL DEFAULT '' COMMENT '摘要模型名称快照',
    `create_time`                datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`                datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id`             bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id`     bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`                 tinyint         NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ai_context_snapshot_session_version` (`session_id`, `version_no`),
    KEY `idx_ai_context_snapshot_session_covered` (`session_id`, `covered_through_message_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '会话上下文快照';

-- 模型调用用量明细：每次模型响应一行
CREATE TABLE `ai_model_usage_event`
(
    `id`                     bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `session_id`             bigint unsigned NOT NULL DEFAULT 0 COMMENT '所属会话ID',
    `user_message_id`        bigint unsigned NOT NULL DEFAULT 0 COMMENT '触发调用的用户消息ID',
    `call_no`                int             NOT NULL DEFAULT 1 COMMENT '同一用户消息中的模型调用序号',
    `usage_type`             varchar(32)     NOT NULL DEFAULT 'CHAT' COMMENT '调用用途：CHAT/CONTEXT_COMPACTION等',
    `model_id`               bigint unsigned NOT NULL DEFAULT 0 COMMENT '模型ID快照',
    `model_name`             varchar(128)    NOT NULL DEFAULT '' COMMENT '模型名称快照',
    `prompt_token_count`     bigint unsigned NOT NULL DEFAULT 0 COMMENT '本次调用prompt token数',
    `completion_token_count` bigint unsigned NOT NULL DEFAULT 0 COMMENT '本次调用completion token数',
    `usage_source`           varchar(16)     NOT NULL DEFAULT 'UNAVAILABLE' COMMENT 'token来源：REPORTED/ESTIMATED/UNAVAILABLE',
    `create_time`            datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`            datetime        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id`         bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id`     bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`             tinyint         NOT NULL DEFAULT 0 COMMENT '软删除标记：0-未删除，1-已删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ai_model_usage_event_message_call` (`user_message_id`, `call_no`),
    KEY `idx_ai_model_usage_event_session_model_time` (`session_id`, `model_id`, `create_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '模型调用token用量明细';

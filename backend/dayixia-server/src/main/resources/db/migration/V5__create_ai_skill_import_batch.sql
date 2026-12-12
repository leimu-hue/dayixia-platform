-- 技能导入与同步增强：暂存批次索引与候选索引（详见 docs/hld/技能导入与同步增强-后端/04-数据库设计.md）
-- 暂存内容不属于正式技能库；清理成功后物理删除索引行，不引入「已清理」状态
-- 不存暂存目录绝对路径：目录由 batch_id 在暂存根下派生，外部不接受文件位置入参
CREATE TABLE `ai_skill_import_batch`
(
    `batch_id`         char(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL COMMENT '批次标识，32位小写十六进制UUID',
    `purpose`          varchar(16)   NOT NULL DEFAULT 'IMPORT' COMMENT '用途：IMPORT-管理员导入，RESYNC-重新同步一次性批次',
    `status`           varchar(16)   NOT NULL DEFAULT 'PREPARING' COMMENT '状态：PREPARING/SELECTABLE/PARTIAL/COMMITTED/EXPIRED/ABANDONED/FAILED',
    `source_type`      varchar(16)   NOT NULL DEFAULT 'UPLOAD' COMMENT '来源：UPLOAD/GITHUB/URL',
    `source_url`       varchar(512)  NOT NULL DEFAULT '' COMMENT '归一化来源地址（不含查询串）；上传为空串',
    `source_ref`       varchar(128)  NOT NULL DEFAULT '' COMMENT '实际分支/标签/提交；上传与直链为空串',
    `scan_root`        varchar(255)  NOT NULL DEFAULT '' COMMENT '批次级扫描根：GITHUB仓库内子目录/URL直链包内子目录；空串表示来源根',
    `source_file_name` varchar(255)  NOT NULL DEFAULT '' COMMENT '上传来源原始文件名，basename清洗后不含路径；GITHUB/URL为空串',
    `active_slot`      varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '活跃槽位：owner:<用户ID>占用，released:<批次ID>或resync:<批次ID>不占槽',
    `archive_bytes`    bigint unsigned NOT NULL DEFAULT 0 COMMENT '来源包落盘字节数',
    `candidate_total`  int           NOT NULL DEFAULT 0 COMMENT '候选技能总数（全量，不受单页上限影响）',
    `warnings`         json          NOT NULL DEFAULT (JSON_ARRAY()) COMMENT '扫描级警告清单',
    `expires_at`       datetime      NOT NULL COMMENT '有效期截止时间，创建时按 ttl 计算写入',
    `create_time`      datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`      datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间，兼保留期起算点',
    `create_user_id`   bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID，兼批次归属隔离粒度',
    `update_user_id`   bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`       tinyint       NOT NULL DEFAULT 0 COMMENT '保留字段，固定0；暂存行物理删除',
    PRIMARY KEY (`batch_id`),
    UNIQUE KEY `uk_batch_active_slot` (`active_slot`),
    KEY `idx_batch_owner_status` (`create_user_id`, `status`),
    KEY `idx_batch_cleanup` (`status`, `expires_at`, `update_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '技能导入暂存批次表';

CREATE TABLE `ai_skill_import_candidate`
(
    `id`              bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    `batch_id`        char(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '所属批次标识',
    `root_path`       varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '技能根相对路径，/ 分隔，区分大小写；根级技能为空串',
    `source_path`     varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_bin NOT NULL DEFAULT '' COMMENT '来源内完整技能目录：剥包装后未裁剪扫描根；根级为空串；提交写入ai_skill.source_path供重新同步',
    `skill_name`      varchar(64)   NOT NULL DEFAULT '' COMMENT '说明文件解析出的技能名称；解析失败为空串',
    `file_count`      int           NOT NULL DEFAULT 0 COMMENT '该技能目录内允许导入的非锚点文件数',
    `status`          varchar(16)   NOT NULL DEFAULT 'READY' COMMENT '候选状态：READY/INVALID',
    `message`         varchar(512)  NOT NULL DEFAULT '' COMMENT '候选状态技术说明；不承载国际化文案',
    `last_result`     varchar(16)   NOT NULL DEFAULT '' COMMENT '最近一次提交结果：空串/CREATED/UPDATED/UNCHANGED/CONFLICT/FAILED',
    `last_error_code` int           NOT NULL DEFAULT 0 COMMENT '最近一次提交失败码；成功为0',
    `create_time`     datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`     datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `create_user_id`  bigint unsigned NOT NULL DEFAULT 0 COMMENT '创建人ID',
    `update_user_id`  bigint unsigned NOT NULL DEFAULT 0 COMMENT '更新人ID',
    `is_deleted`      tinyint       NOT NULL DEFAULT 0 COMMENT '保留字段，固定0；暂存行物理删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_candidate_batch_root` (`batch_id`, `root_path`),
    KEY `idx_candidate_batch_id` (`batch_id`, `id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_unicode_ci COMMENT = '技能导入暂存候选表';

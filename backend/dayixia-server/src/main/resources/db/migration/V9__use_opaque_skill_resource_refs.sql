ALTER TABLE `ai_skill`
    DROP INDEX `uk_ai_skill_storage_key`,
    CHANGE COLUMN `storage_key` `resource_ref` varchar(255) NOT NULL DEFAULT '' COMMENT '技能版本不透明资源引用',
    ADD UNIQUE KEY `uk_ai_skill_resource_ref` (`resource_ref`);

ALTER TABLE `ai_skill_import_batch`
    ADD COLUMN `package_resource_ref` varchar(64) NOT NULL DEFAULT '' COMMENT '原始包不透明资源引用'
    AFTER `source_file_name`;

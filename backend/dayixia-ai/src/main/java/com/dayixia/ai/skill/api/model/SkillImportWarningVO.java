package com.dayixia.ai.skill.api.model;

/**
 * 导入警告。
 *
 * @param code    警告码：SKIPPED_FILE / IGNORED_SYSTEM_FILE / NAME_DIR_MISMATCH / RESOURCE_OUTSIDE_BUNDLE
 * @param path    相关路径，无则为空串
 * @param message 英文技术说明，不展示给最终用户
 */
public record SkillImportWarningVO(String code, String path, String message) {
}

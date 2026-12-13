package com.dayixia.ai.skill.domain;

/**
 * 技能文件写入结果。
 *
 * @param resourceId 技能版本资源 ID
 * @param fileCount  资源文件数（不含 {@code SKILL.md}）
 * @param totalSize  全部文件字节数（含 {@code SKILL.md}）
 */
public record StoredPackage(Long resourceId, int fileCount, int totalSize) {
}

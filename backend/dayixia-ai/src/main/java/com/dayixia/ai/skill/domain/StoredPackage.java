package com.dayixia.ai.skill.domain;

/**
 * 技能文件写入结果。
 *
 * @param resourceRef 技能版本不可变资源引用
 * @param fileCount  资源文件数（不含 {@code SKILL.md}）
 * @param totalSize  全部文件字节数（含 {@code SKILL.md}）
 */
public record StoredPackage(String resourceRef, int fileCount, int totalSize) {
}

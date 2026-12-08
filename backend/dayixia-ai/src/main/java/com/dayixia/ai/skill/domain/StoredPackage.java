package com.dayixia.ai.skill.domain;

/**
 * 技能文件写入结果。
 *
 * @param storageKey 技能版本目录键（{@code {技能名}/{revision}-{UUID}}）
 * @param fileCount  资源文件数（不含 {@code SKILL.md}）
 * @param totalSize  全部文件字节数（含 {@code SKILL.md}）
 */
public record StoredPackage(String storageKey, int fileCount, int totalSize) {
}

package com.dayixia.ai.skill.importer.model;

/**
 * ZIP 条目在当前路径空间中的位置与其原始条目名。
 *
 * @param path      可能已剥掉包装目录与扫描根的相对路径
 * @param entryName 原始 ZIP 条目名，用于资源流二次扫描时定位内容
 */
public record SkillArchiveEntry(String path, String entryName) {
}

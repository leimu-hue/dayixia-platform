package com.dayixia.ai.skill.importer.model;

import java.util.List;

/**
 * 剥掉单层包装目录后的条目与前缀。
 *
 * @param entries 剥包装后的条目
 * @param prefix  被剥掉的前缀（含结尾 {@code /}），未剥时为空串
 */
public record SkillArchiveStripped(List<SkillArchiveEntry> entries, String prefix) {
}

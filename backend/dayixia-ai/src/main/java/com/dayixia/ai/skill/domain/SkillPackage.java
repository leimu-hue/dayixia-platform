package com.dayixia.ai.skill.domain;

import com.dayixia.ai.skill.api.model.SkillImportWarningVO;

import java.util.List;

/**
 * 解析后的技能包：一个技能的名称、描述、正文与文本资源。
 *
 * @param frontmatter frontmatter 字段
 * @param content     指令正文
 * @param files       文本资源（不含 {@code SKILL.md}）
 * @param warnings    解析警告（被跳过文件、目录名不一致等）
 */
public record SkillPackage(SkillFrontmatter frontmatter, String content, List<SkillFileContent> files,
                           List<SkillImportWarningVO> warnings) {
}

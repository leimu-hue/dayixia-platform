package com.dayixia.ai.skill.api.model;

import java.util.List;
import java.util.Map;

/**
 * 运行时加载的完整技能版本定义。
 *
 * @param skillId      技能 ID
 * @param versionId    版本 ID
 * @param skillName    技能名称
 * @param revision     修订号
 * @param description  技能描述
 * @param whenToUse    使用提示
 * @param metadata     frontmatter 元数据
 * @param entryContent 入口文件正文
 * @param files        资源文件索引
 */
public record SkillVersionDefinition(
        Long skillId,
        Long versionId,
        String skillName,
        Integer revision,
        String description,
        String whenToUse,
        Map<String, Object> metadata,
        String entryContent,
        List<SkillVersionFileVO> files) {
}

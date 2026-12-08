package com.dayixia.ai.skill.api.model;

/**
 * 多技能包的候选技能。
 *
 * @param path 候选技能根路径，可直接作为下次请求的 path
 * @param name 候选技能的 frontmatter name
 */
public record SkillImportCandidateVO(String path, String name) {
}

package com.dayixia.ai.skill.domain;

import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.entity.AiSkillFile;

import java.util.List;

/**
 * 运行期技能定义：技能元数据 + 入口正文 + 资源索引。
 *
 * @param skill        技能元数据
 * @param entryContent {@code SKILL.md} 正文
 * @param files        资源索引（只含路径、大小、摘要）
 */
public record SkillDefinition(AiSkill skill, String entryContent, List<AiSkillFile> files, Long versionId) {

    public SkillDefinition(AiSkill skill, String entryContent, List<AiSkillFile> files) {
        this(skill, entryContent, files, 0L);
    }
}

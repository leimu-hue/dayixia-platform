package com.dayixia.ai.skill.converter;

import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.domain.SkillFrontmatter;
import com.dayixia.ai.skill.domain.SkillPackage;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.support.SkillMetadataCodec;
import com.dayixia.ai.support.ExtParamsCodec;
import com.dayixia.common.enums.EnabledStatus;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证技能实体映射。
 */
class SkillConverterTest {

    private final SkillConverter converter = new SkillConverterImpl(
            new SkillMetadataCodec(new ExtParamsCodec(new ObjectMapper())));

    @Test
    void toUnpublishedSkill_initializesUnpublishedSkillDefaults() {
        SkillPackage pkg = new SkillPackage(
                new SkillFrontmatter("admin-page-builder", "描述", "使用提示", "{}"),
                "# 指令", List.of(), List.of());

        AiSkill skill = converter.toUnpublishedSkill(pkg);

        assertThat(skill.getName()).isEqualTo("admin-page-builder");
        assertThat(skill.getStatus()).isEqualTo(EnabledStatus.ENABLED);
        assertThat(skill.getSourceType()).isEqualTo(SkillSourceType.UPLOAD);
        assertThat(skill.getCurrentVersionId()).isZero();
        assertThat(skill.getDescription()).isEmpty();
        assertThat(skill.getMetadata()).isEqualTo("{}");
    }
}

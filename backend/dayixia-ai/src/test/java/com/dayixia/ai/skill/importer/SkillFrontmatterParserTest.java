package com.dayixia.ai.skill.importer;

import com.dayixia.ai.modelconfig.support.ExtParamsCodec;
import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.ai.skill.domain.SkillDocument;
import com.dayixia.ai.skill.support.SkillMetadataCodec;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * frontmatter 解析与校验行为测试（对应测试计划 2.1）。
 */
class SkillFrontmatterParserTest {

    private final SkillFrontmatterParser parser = new SkillFrontmatterParser(
            new SkillImportProperties(null, null, null, null, null, null, null, null, null, null, null, null, null,
                    null, null, null, null),
            new SkillMetadataCodec(new ExtParamsCodec(new ObjectMapper())));

    @Test
    void parse_returnsFrontmatterAndStrippedBody() {
        SkillDocument document = parser.parse("""
                ---
                name: admin-page-builder
                description:  生成后台管理页面时使用
                whenToUse: 用户要求搭建管理后台时
                metadata:
                  author: dayixia
                  version: 1.0.0
                ---
                
                # 后台管理页面生成
                
                1. 先确认实体与字段。
                """);

        assertThat(document.frontmatter().name()).isEqualTo("admin-page-builder");
        assertThat(document.frontmatter().description()).isEqualTo("生成后台管理页面时使用");
        assertThat(document.frontmatter().whenToUse()).isEqualTo("用户要求搭建管理后台时");
        assertThat(document.frontmatter().metadataJson()).contains("\"author\":\"dayixia\"");
        assertThat(document.content()).startsWith("# 后台管理页面生成");
    }

    @Test
    void parse_missingFrontmatterIsRejected() {
        assertInvalid("# no frontmatter\n\nbody", "frontmatter");
    }

    @Test
    void parse_unclosedFrontmatterIsRejected() {
        assertInvalid("---\nname: admin-page-builder\n\nbody", "frontmatter");
    }

    @Test
    void parse_nonKebabNameIsRejected() {
        assertInvalid("---\nname: Admin_Page\ndescription: d\n---\n\nbody", "name");
    }

    @Test
    void parse_emptyBodyIsRejected() {
        assertInvalid("---\nname: admin-page-builder\ndescription: d\n---\n\n   \n", "content");
    }

    @Test
    void parse_missingDescriptionIsRejected() {
        assertInvalid("---\nname: admin-page-builder\n---\n\nbody", "description");
    }

    @Test
    void parse_ignoresDshInvocationFlags() {
        SkillDocument document = parser.parse("""
                ---
                name: admin-page-builder
                description: d
                disable-model-invocation: true
                user-invocable: false
                ---
                
                body
                """);

        assertThat(document.frontmatter().name()).isEqualTo("admin-page-builder");
    }

    @Test
    void parse_nonObjectMetadataIsRejected() {
        assertInvalid("---\nname: admin-page-builder\ndescription: d\nmetadata:\n  - a\n---\n\nbody", "metadata");
    }

    @Test
    void parse_stripsByteOrderMark() {
        SkillDocument document = parser.parse("\uFEFF---\nname: admin-page-builder\ndescription: d\n---\n\nbody");

        assertThat(document.frontmatter().name()).isEqualTo("admin-page-builder");
    }

    private void assertInvalid(String markdown, String detail) {
        assertThatThrownBy(() -> parser.parse(markdown))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> {
                    BusinessException business = (BusinessException) thrown;
                    assertThat(business.getErrorCode()).isEqualTo(ErrorCode.SKILL_PACKAGE_INVALID);
                    assertThat(business.getArgs()).containsExactly(detail);
                });
    }
}

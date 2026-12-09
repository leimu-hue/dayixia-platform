package com.dayixia.ai.skill.service;

import com.dayixia.ai.skill.api.model.SkillCatalogItemVO;
import com.dayixia.ai.skill.config.SkillCatalogProperties;
import com.dayixia.ai.skill.domain.SkillDefinition;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.entity.AiSkillFile;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 目录与指令块渲染测试（对应测试计划 2.7）。
 */
class SkillContentRendererTest {

    private final SkillContentRenderer renderer = new SkillContentRenderer(new SkillCatalogProperties(20));

    @Test
    void renderCatalog_emptyItemsReturnEmptyText() {
        assertThat(renderer.renderCatalog(List.of())).isEmpty();
    }

    @Test
    void renderCatalog_escapesXmlAndTruncatesDescription() {
        String text = renderer.renderCatalog(List.of(
                new SkillCatalogItemVO("admin-page-builder", "生成 <后台> & 页面时使用，覆盖查询、分页、表单与权限")));

        assertThat(text).startsWith("<system-reminder>");
        assertThat(text).contains("- `admin-page-builder`: 生成 &lt;后台&gt; &amp; 页面时使用，");
        assertThat(text).contains("…");
        assertThat(text).endsWith("</system-reminder>");
    }

    @Test
    void renderCatalog_escapesXmlSpecialCharactersInNameAndDescription() {
        String text = renderer.renderCatalog(List.of(
                new SkillCatalogItemVO("a&b\"c'd", "q\" ' & <x>")));

        assertThat(text).contains("- `a&amp;b&quot;c&apos;d`: q&quot; &apos; &amp; &lt;x&gt;");
    }

    @Test
    void renderSkillContent_listsResourcesAndKeepsBodyVerbatim() {
        AiSkill skill = new AiSkill();
        skill.setName("admin-page-builder");
        AiSkillFile file = new AiSkillFile();
        file.setPath("references/table.md");
        file.setSize(12);
        String text = renderer.renderSkillContent(new SkillDefinition(skill, "# 指令\n\n<b>原文</b>", List.of(file)));

        assertThat(text).startsWith("<skill_content name=\"admin-page-builder\">");
        assertThat(text).contains("- `references/table.md` (12 bytes)");
        assertThat(text).contains("<skill_instructions>\n# 指令\n\n<b>原文</b>\n</skill_instructions>");
        assertThat(text).endsWith("</skill_content>");
    }

    @Test
    void renderSkillContent_escapesXmlSpecialCharactersInNameAndResourcePath() {
        AiSkill skill = new AiSkill();
        skill.setName("a&b\"c'd<e>");
        AiSkillFile file = new AiSkillFile();
        file.setPath("refs/a&b\"c'd.md");
        file.setSize(1);

        String text = renderer.renderSkillContent(new SkillDefinition(skill, "body", List.of(file)));

        assertThat(text).startsWith("<skill_content name=\"a&amp;b&quot;c&apos;d&lt;e&gt;\">");
        assertThat(text).contains("- `refs/a&amp;b&quot;c&apos;d.md` (1 bytes)");
    }

    @Test
    void renderSkillContent_withoutResourcesSaysSo() {
        AiSkill skill = new AiSkill();
        skill.setName("plain-skill");

        String text = renderer.renderSkillContent(new SkillDefinition(skill, "body", List.of()));

        assertThat(text).contains("This skill has no additional resource files.");
    }

    @Test
    void normalizeDescription_collapsesWhitespaceAndControlCharacters() {
        assertThat(renderer.normalizeDescription("  生成\u0000后台   管理\n页面  ")).isEqualTo("生成后台 管理 页面");
    }
}

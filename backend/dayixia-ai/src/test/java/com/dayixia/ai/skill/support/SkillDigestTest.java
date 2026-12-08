package com.dayixia.ai.skill.support;

import com.dayixia.ai.skill.domain.SkillFileContent;
import com.dayixia.ai.skill.domain.SkillFrontmatter;
import com.dayixia.ai.skill.domain.SkillPackage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 包摘要口径测试（对应测试计划 2.5）：只覆盖名称、正文与资源，不含可编辑字段。
 */
class SkillDigestTest {

    private static SkillPackage pkg(String description, String whenToUse, String metadataJson) {
        return new SkillPackage(frontmatter(description, metadataJson), "body", List.of(file("a.md", "1")), List.of());
    }

    private static SkillFrontmatter frontmatter(String description, String metadataJson) {
        return new SkillFrontmatter("admin-page-builder", description, "when", metadataJson);
    }

    private static SkillFileContent file(String path, String content) {
        return SkillFileContent.of(path, content.getBytes(UTF_8));
    }

    @Test
    void compute_sameContentProducesSameDigest() {
        assertThat(SkillDigest.compute(pkg("desc-a", "when-a", "{}")))
                .isEqualTo(SkillDigest.compute(pkg("desc-b", "when-b", "{\"author\":\"x\"}")));
    }

    @Test
    void compute_ignoresResourceOrder() {
        SkillPackage left = new SkillPackage(frontmatter("desc", "{}"), "body",
                List.of(file("a.md", "1"), file("b.md", "2")), List.of());
        SkillPackage right = new SkillPackage(frontmatter("desc", "{}"), "body",
                List.of(file("b.md", "2"), file("a.md", "1")), List.of());

        assertThat(SkillDigest.compute(left)).isEqualTo(SkillDigest.compute(right));
    }

    @Test
    void compute_changesWhenBodyOrResourceContentChanges() {
        String base = SkillDigest.compute(pkg("desc", "when", "{}"));
        SkillPackage bodyChanged = new SkillPackage(frontmatter("desc", "{}"), "body2",
                List.of(file("a.md", "1")), List.of());
        SkillPackage resourceChanged = new SkillPackage(frontmatter("desc", "{}"), "body",
                List.of(file("a.md", "9")), List.of());

        assertThat(SkillDigest.compute(bodyChanged)).isNotEqualTo(base);
        assertThat(SkillDigest.compute(resourceChanged)).isNotEqualTo(base);
    }

    @Test
    void sha256_returnsLowercaseHex() {
        assertThat(SkillDigest.sha256("abc".getBytes(UTF_8)))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }
}

package com.dayixia.ai.skill.converter;

import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.api.enums.SkillVersionStatus;
import com.dayixia.ai.skill.domain.SkillFileContent;
import com.dayixia.ai.skill.domain.SkillFrontmatter;
import com.dayixia.ai.skill.domain.SkillPackage;
import com.dayixia.ai.skill.domain.SkillSourcePayload;
import com.dayixia.ai.skill.domain.StoredPackage;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.entity.AiSkillFile;
import com.dayixia.ai.skill.entity.AiSkillVersion;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证技能版本、快照和资源索引的 MapStruct 映射。
 */
class SkillVersionConverterTest {

    private final SkillVersionConverter converter = new SkillVersionConverterImpl();

    @Test
    void toNewEdit_mapsImportedPackageAndSource() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 17, 12, 0);
        SkillPackage pkg = new SkillPackage(
                new SkillFrontmatter("admin-page-builder", "描述", "使用提示", "{\"owner\":\"team\"}"),
                "# 指令", List.of(SkillFileContent.of("guide.md", "指南")), List.of());
        SkillSourcePayload source = new SkillSourcePayload(
                SkillSourceType.GITHUB, "https://github.com/acme/skills", "main", "");

        AiSkillVersion version = converter.toNewEdit(7L, pkg, source, "admin-page-builder", "digest",
                new StoredPackage(13L, 1, 24), 5L, 9L, now);

        assertThat(version.getSkillId()).isEqualTo(7L);
        assertThat(version.getRevision()).isZero();
        assertThat(version.getResourceId()).isEqualTo(13L);
        assertThat(version.getPackageDigest()).isEqualTo("digest");
        assertThat(version.getDescriptionSnapshot()).isEqualTo("描述");
        assertThat(version.getSourceType()).isEqualTo(SkillSourceType.GITHUB);
        assertThat(version.getSourcePath()).isEqualTo("admin-page-builder");
        assertThat(version.getPublishStatus()).isEqualTo(SkillVersionStatus.EDIT);
        assertThat(version.getBaseVersionId()).isEqualTo(5L);
        assertThat(version.getCreateUserId()).isEqualTo(9L);
        assertThat(version.getUpdateUserId()).isEqualTo(9L);
        assertThat(version.getPublishedTime()).isEqualTo(now);
    }

    @Test
    void applyVersionSnapshot_updatesSnapshotFieldsOnly() {
        AiSkill skill = new AiSkill();
        skill.setName("preserved-name");
        AiSkillVersion version = new AiSkillVersion();
        version.setDescriptionSnapshot("new description");
        version.setMetadataSnapshot("{}");
        version.setSourceType(SkillSourceType.URL);
        version.setResourceId(13L);
        version.setFileCount(2);

        converter.applyVersionSnapshot(version, skill);

        assertThat(skill.getName()).isEqualTo("preserved-name");
        assertThat(skill.getDescription()).isEqualTo("new description");
        assertThat(skill.getMetadata()).isEqualTo("{}");
        assertThat(skill.getSourceType()).isEqualTo(SkillSourceType.URL);
        assertThat(skill.getResourceId()).isEqualTo(13L);
        assertThat(skill.getFileCount()).isEqualTo(2);
    }

    @Test
    void toSkillFile_mapsIndexValuesAndSetsActiveMarker() {
        AiSkillFile file = converter.toSkillFile(7L, 13L, "guide.md", 24, "sha256");

        assertThat(file.getSkillId()).isEqualTo(7L);
        assertThat(file.getVersionId()).isEqualTo(13L);
        assertThat(file.getPath()).isEqualTo("guide.md");
        assertThat(file.getSize()).isEqualTo(24);
        assertThat(file.getSha256()).isEqualTo("sha256");
        assertThat(file.getDeleted()).isZero();
    }
}

package com.dayixia.ai.skill.importer;

import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.domain.SkillSourceLocation;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 远程地址解析测试（对应测试计划 2.10）：GitHub 页面形态与直链形态。
 */
class SkillSourceLocatorTest {

    private final SkillSourceLocator locator = new SkillSourceLocator();

    @Test
    void locate_repositoryRootKeepsRefEmptyForDefaultBranch() {
        SkillSourceLocation location = locator.locate("https://github.com/dayixia/skills", null, null);

        assertThat(location.sourceType()).isEqualTo(SkillSourceType.GITHUB);
        assertThat(location.owner()).isEqualTo("dayixia");
        assertThat(location.repo()).isEqualTo("skills");
        assertThat(location.ref()).isEmpty();
        assertThat(location.scanRoot()).isEmpty();
        assertThat(location.sourceUrl()).isEqualTo("https://github.com/dayixia/skills");
    }

    @Test
    void locate_treeAddressCarriesRefAndPath() {
        SkillSourceLocation location = locator.locate(
                "https://github.com/dayixia/skills/tree/main/admin-page-builder", null, null);

        assertThat(location.ref()).isEqualTo("main");
        assertThat(location.scanRoot()).isEqualTo("admin-page-builder");
    }

    @Test
    void locate_blobMarkdownTakesParentDirectory() {
        SkillSourceLocation location = locator.locate(
                "https://github.com/dayixia/skills/blob/main/admin-page-builder/SKILL.md", null, null);

        assertThat(location.ref()).isEqualTo("main");
        assertThat(location.scanRoot()).isEqualTo("admin-page-builder");
    }

    @Test
    void locate_requestParamsOverrideAddressValues() {
        SkillSourceLocation location = locator.locate(
                "https://github.com/dayixia/skills/tree/main/old", "dev", "new-skill");

        assertThat(location.ref()).isEqualTo("dev");
        assertThat(location.scanRoot()).isEqualTo("new-skill");
    }

    @Test
    void locate_rawMarkdownIsDirectSource() {
        SkillSourceLocation location = locator.locate(
                "https://raw.githubusercontent.com/dayixia/skills/main/admin-page-builder/SKILL.md", null, null);

        assertThat(location.sourceType()).isEqualTo(SkillSourceType.URL);
        assertThat(location.filename()).isEqualTo("SKILL.md");
        assertThat(location.sourceUrl())
                .isEqualTo("https://raw.githubusercontent.com/dayixia/skills/main/admin-page-builder/SKILL.md");
    }

    @Test
    void locate_directZipIsDirectSource() {
        SkillSourceLocation location = locator.locate("https://github.com/dayixia/skills/archive/main.zip",
                null, null);

        assertThat(location.sourceType()).isEqualTo(SkillSourceType.URL);
        assertThat(location.filename()).isEqualTo("main.zip");
    }

    @Test
    void locate_unsupportedGithubPathIsRejected() {
        assertThatThrownBy(() -> locator.locate("https://github.com/dayixia/skills/issues/1", null, null))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_SOURCE_UNSUPPORTED));
    }

    @Test
    void locate_nonZipOrMarkdownDirectLinkIsRejected() {
        assertThatThrownBy(() -> locator.locate("https://example.com/skills/index.html", null, null))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_SOURCE_UNSUPPORTED));
    }

    @Test
    void locate_repositoryWithGitSuffixStripsSuffix() {
        SkillSourceLocation location = locator.locate("https://github.com/dayixia/skills.git", null, null);

        assertThat(location.repo()).isEqualTo("skills");
        assertThat(location.sourceUrl()).isEqualTo("https://github.com/dayixia/skills.git");
    }

    @Test
    void locate_hostlessAddressIsRejected() {
        for (String address : new String[]{"github.com/dayixia/skills", "/skills/archive.zip",
                "https:///skills/archive.zip", "mailto:skills.zip"}) {
            assertThatThrownBy(() -> locator.locate(address, null, null))
                    .isInstanceOf(BusinessException.class)
                    .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                            .isEqualTo(ErrorCode.SKILL_SOURCE_UNSUPPORTED));
        }
    }
}

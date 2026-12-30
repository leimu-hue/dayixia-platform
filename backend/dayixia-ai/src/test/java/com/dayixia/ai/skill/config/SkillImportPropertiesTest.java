package com.dayixia.ai.skill.config;

import com.dayixia.ai.support.archive.model.ArchiveLimits;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 技能导入配置默认值与兜底行为测试。
 */
class SkillImportPropertiesTest {

    @Test
    void defaultsApplyWhenAllValuesMissing() {
        SkillImportProperties properties = new SkillImportProperties(
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);

        assertThat(properties.maxPackageSize()).isEqualTo(DataSize.ofMegabytes(10));
        assertThat(properties.maxExtractedSize()).isEqualTo(DataSize.ofMegabytes(10));
        assertThat(properties.maxFileSize()).isEqualTo(DataSize.ofMegabytes(1));
        assertThat(properties.maxContentSize()).isEqualTo(DataSize.ofKilobytes(256));
        assertThat(properties.maxFiles()).isEqualTo(200);
        assertThat(properties.maxPathDepth()).isEqualTo(5);
        assertThat(properties.connectTimeout()).isEqualTo(Duration.ofSeconds(5));
        assertThat(properties.readTimeout()).isEqualTo(Duration.ofSeconds(180));
        assertThat(properties.maxRedirects()).isEqualTo(3);
        assertThat(properties.allowedHosts()).containsExactly("github.com", "api.github.com",
                "codeload.github.com", "raw.githubusercontent.com");
        assertThat(properties.githubApiBaseUrl()).isEqualTo("https://api.github.com");
        assertThat(properties.allowLocalAddress()).isFalse();
        assertThat(properties.githubToken()).isEmpty();
        assertThat(properties.userAgent()).isEqualTo("dayixia-skill-importer/1.0");
        assertThat(properties.textExtensions()).containsExactly(
                "md", "markdown", "txt", "json", "yaml", "yml", "csv", "tsv", "xml");
        assertThat(properties.maxCandidates()).isEqualTo(5);
        assertThat(properties.maxBatchSize()).isEqualTo(20);
        ArchiveLimits limits = properties.archiveLimits();
        assertThat(limits.maxZipBytes()).isEqualTo(DataSize.ofMegabytes(10).toBytes());
        assertThat(limits.maxFiles()).isEqualTo(200);
        assertThat(limits.allowedHosts()).contains("github.com", "api.github.com");
        assertThat(limits.allowLocalAddress()).isFalse();
    }

    @Test
    void textExtensionsAreNormalizedAndDeduplicated() {
        SkillImportProperties properties = new SkillImportProperties(null, null, null, null, null, null,
                null, null, null, null, null, null, null, null,
                List.of(" .MD ", "TXT", "txt", "", "  "), null, null);

        assertThat(properties.textExtensions()).containsExactly("md", "txt");
    }

    @Test
    void hostsAreNormalizedAndDeduplicated() {
        SkillImportProperties properties = new SkillImportProperties(null, null, null, null, null, null,
                null, null, null, List.of(" Gitee.com ", "gitee.com", "  "), null, null, null, null, null,
                null, null);

        assertThat(properties.allowedHosts()).containsExactly("gitee.com");
    }

    @Test
    void nonPositiveValuesFallBackAndHostsAreNormalized() {
        SkillImportProperties properties = new SkillImportProperties(
                DataSize.ofBytes(0), null, null, null, 0, -1, Duration.ZERO, Duration.ofSeconds(-1), 99,
                List.of(" Gitee.com ", "  "), true, "https://api.github.com/", " ghp_token ", " agent/2.0 ", null,
                null, null);

        assertThat(properties.maxPackageSize()).isEqualTo(DataSize.ofMegabytes(10));
        assertThat(properties.maxFiles()).isEqualTo(200);
        assertThat(properties.maxPathDepth()).isEqualTo(5);
        assertThat(properties.connectTimeout()).isEqualTo(Duration.ofSeconds(5));
        assertThat(properties.readTimeout()).isEqualTo(Duration.ofSeconds(180));
        assertThat(properties.maxRedirects()).isEqualTo(10);
        assertThat(properties.allowedHosts()).containsExactly("gitee.com");
        assertThat(properties.allowLocalAddress()).isTrue();
        assertThat(properties.githubApiBaseUrl()).isEqualTo("https://api.github.com");
        assertThat(properties.githubToken()).isEqualTo("ghp_token");
        assertThat(properties.userAgent()).isEqualTo("agent/2.0");
    }

    @Test
    void githubTokenNeverAppearsInToString() {
        SkillImportProperties properties = new SkillImportProperties(null, null, null, null, null, null, null,
                null, null, null, null, null, "ghp_secret", null, null, null, null);

        assertThat(properties.toString()).contains("githubToken=***").doesNotContain("ghp_secret");
    }

    @Test
    void batchLimitsFallBackAndAreCapped() {
        SkillImportProperties zero = new SkillImportProperties(null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, 0, -1);
        assertThat(zero.maxCandidates()).isEqualTo(5);
        assertThat(zero.maxBatchSize()).isEqualTo(20);

        SkillImportProperties capped = new SkillImportProperties(null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, 999, 999);
        assertThat(capped.maxCandidates()).isEqualTo(50);
        assertThat(capped.maxBatchSize()).isEqualTo(50);
    }

    @Test
    void nonHttpsGithubApiBaseUrlFailsFast() {
        assertThatThrownBy(() -> new SkillImportProperties(null, null, null, null, null, null, null, null, null,
                null, null, "http://api.github.com", null, null, null, null, null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("https");
    }

    @Test
    void catalogDescriptionLengthIsClamped() {
        assertThat(new SkillCatalogProperties(null).descriptionMaxLength()).isEqualTo(500);
        assertThat(new SkillCatalogProperties(1).descriptionMaxLength()).isEqualTo(3);
        assertThat(new SkillCatalogProperties(5000).descriptionMaxLength()).isEqualTo(1000);
    }

}

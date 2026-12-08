package com.dayixia.ai.skill.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 技能配置绑定测试：验证 application.yml 中的 kebab-case 键能绑定到 record 配置类。
 *
 * <p>模块内不启动完整 Spring 容器，只用 ApplicationContextRunner 验证绑定形状。
 */
class SkillPropertiesBindingTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(BindingConfig.class);

    @Test
    void bindsSkillImportCatalogAndStorageProperties() {
        runner.withPropertyValues(
                        "dayixia.ai.skill.import.max-package-size=10MB",
                        "dayixia.ai.skill.import.max-extracted-size=10MB",
                        "dayixia.ai.skill.import.max-file-size=1MB",
                        "dayixia.ai.skill.import.max-content-size=256KB",
                        "dayixia.ai.skill.import.max-files=200",
                        "dayixia.ai.skill.import.max-path-depth=5",
                        "dayixia.ai.skill.import.connect-timeout=5s",
                        "dayixia.ai.skill.import.read-timeout=180s",
                        "dayixia.ai.skill.import.max-redirects=3",
                        "dayixia.ai.skill.import.allowed-hosts[0]=github.com",
                        "dayixia.ai.skill.import.allowed-hosts[1]=api.github.com",
                        "dayixia.ai.skill.import.github-api-base-url=https://api.github.com",
                        "dayixia.ai.skill.import.github-token=ghp_binding",
                        "dayixia.ai.skill.import.allow-local-address=true",
                        "dayixia.ai.skill.import.user-agent=dayixia-skill-importer/1.0",
                        "dayixia.ai.skill.import.text-extensions[0]=md",
                        "dayixia.ai.skill.import.text-extensions[1]=yaml",
                        "dayixia.ai.skill.catalog.description-max-length=500",
                        "dayixia.ai.skill.storage.root=./data/skills")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    SkillImportProperties properties = context.getBean(SkillImportProperties.class);
                    assertThat(properties.maxPackageSize()).isEqualTo(DataSize.ofMegabytes(10));
                    assertThat(properties.maxContentSize()).isEqualTo(DataSize.ofKilobytes(256));
                    assertThat(properties.connectTimeout()).isEqualTo(Duration.ofSeconds(5));
                    assertThat(properties.allowedHosts()).containsExactly("github.com", "api.github.com");
                    assertThat(properties.githubToken()).isEqualTo("ghp_binding");
                    assertThat(properties.allowLocalAddress()).isTrue();
                    assertThat(properties.textExtensions()).containsExactly("md", "yaml");
                    assertThat(context.getBean(SkillCatalogProperties.class).descriptionMaxLength()).isEqualTo(500);
                    assertThat(context.getBean(SkillStorageProperties.class).root()).isEqualTo("./data/skills");
                });
    }

    @Test
    void bindsDefaultsWhenSectionIsMissing() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            SkillImportProperties properties = context.getBean(SkillImportProperties.class);
            assertThat(properties.maxFiles()).isEqualTo(200);
            assertThat(properties.readTimeout()).isEqualTo(Duration.ofSeconds(180));
            assertThat(context.getBean(SkillCatalogProperties.class).descriptionMaxLength()).isEqualTo(500);
            assertThat(context.getBean(SkillStorageProperties.class).root())
                    .isEqualTo(SkillStorageProperties.DEFAULT_ROOT);
        });
    }

    @Configuration
    @EnableConfigurationProperties({SkillImportProperties.class, SkillCatalogProperties.class,
            SkillStorageProperties.class})
    static class BindingConfig {
    }
}

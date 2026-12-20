package com.dayixia.ai.runtime.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证对话运行时配置的默认值与绑定。
 */
class ChatPropertiesTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(BindingConfig.class);

    @Test
    void defaultsWhenSectionIsMissing() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            ChatProperties properties = context.getBean(ChatProperties.class);
            assertThat(properties.timeout()).isEqualTo(Duration.ofSeconds(120));
            assertThat(properties.staleAfter()).isEqualTo(Duration.ofMinutes(10));
            assertThat(properties.maxToolIterations()).isEqualTo(8);
            assertThat(properties.maxContentBytes()).isEqualTo(32 * 1024);
            assertThat(properties.titleMaxCodePoints()).isEqualTo(20);
            assertThat(properties.toolResultMaxBytes()).isEqualTo(16_384);
            assertThat(properties.toolResultStoreMaxBytes()).isEqualTo(65_536);
        });
    }

    @Test
    void nonPositiveValuesFallBackToDefaults() {
        ChatProperties properties = new ChatProperties(null, null, 0, -1, 0, 0, -1, null);
        assertThat(properties.maxToolIterations()).isEqualTo(8);
        assertThat(properties.maxContentBytes()).isEqualTo(32 * 1024);
        assertThat(properties.titleMaxCodePoints()).isEqualTo(20);
        assertThat(properties.toolResultMaxBytes()).isEqualTo(16_384);
        assertThat(properties.toolResultStoreMaxBytes()).isEqualTo(65_536);
    }

    @Test
    void bindsConfiguredValues() {
        runner.withPropertyValues(
                        "dayixia.ai.chat.max-content-bytes=1024",
                        "dayixia.ai.chat.title-max-code-points=8",
                        "dayixia.ai.chat.tool-result-max-bytes=2048",
                        "dayixia.ai.chat.tool-result-store-max-bytes=4096")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    ChatProperties properties = context.getBean(ChatProperties.class);
                    assertThat(properties.maxContentBytes()).isEqualTo(1024);
                    assertThat(properties.titleMaxCodePoints()).isEqualTo(8);
                    assertThat(properties.toolResultMaxBytes()).isEqualTo(2048);
                    assertThat(properties.toolResultStoreMaxBytes()).isEqualTo(4096);
                });
    }

    @Configuration
    @EnableConfigurationProperties(ChatProperties.class)
    static class BindingConfig {
    }
}

package com.dayixia.ai.support.archive.model;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证归档访问限制拒绝无效值，不在值对象内部静默回落。
 */
class ArchiveLimitsTest {

    @Test
    void constructor_normalizesAllowedHostsAndUserAgent() {
        ArchiveLimits limits = new ArchiveLimits(1024, 2048, 2, 512,
                Duration.ofSeconds(1), Duration.ofSeconds(2), Duration.ofSeconds(3), 1,
                List.of(" GitHub.com "), false, " archive-test ");

        assertThat(limits.allowedHosts()).containsExactly("github.com");
        assertThat(limits.userAgent()).isEqualTo("archive-test");
    }

    @Test
    void constructor_rejectsMissingTimeoutInsteadOfUsingFallback() {
        assertThatThrownBy(() -> new ArchiveLimits(1024, 2048, 2, 512,
                null, Duration.ofSeconds(2), Duration.ofSeconds(3), 1,
                List.of("github.com"), false, "archive-test"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Archive timeouts must be positive");
    }

    @Test
    void constructor_rejectsControlCharactersInUserAgent() {
        assertThatThrownBy(() -> new ArchiveLimits(1024, 2048, 2, 512,
                Duration.ofSeconds(1), Duration.ofSeconds(2), Duration.ofSeconds(3), 1,
                List.of("github.com"), false, "archive\r\nInjected: true"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("User-Agent is required and must not contain control characters");
    }
}

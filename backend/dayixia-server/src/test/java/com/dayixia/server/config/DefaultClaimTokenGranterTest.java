package com.dayixia.server.config;

import com.dayixia.ai.runtime.config.ChatProperties;
import com.dayixia.ai.workspace.config.ProjectImportProperties;
import com.dayixia.ai.workspace.config.ProjectProperties;
import com.dayixia.common.claim.ClaimGrant;
import com.dayixia.common.claim.ClaimTokenGranter;
import com.dayixia.common.enums.ClaimDomain;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 统一凭证授予契约与实现测试（对应测试计划 2.10）。
 */
class DefaultClaimTokenGranterTest {

    private static final Pattern UUID_PATTERN =
            Pattern.compile("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$");

    private static ChatProperties chatProperties(Duration staleAfter) {
        return new ChatProperties(Duration.ofSeconds(120), staleAfter, 8, 32768, 20, 16384, 65536, null);
    }

    private static ProjectImportProperties importProperties(Duration totalTimeout) {
        return new ProjectImportProperties(null, null, null, null, null, null, null, totalTimeout,
                null, null, null);
    }

    private static ClaimTokenGranter granter(Duration staleAfter, Duration importTimeout) {
        return new DefaultClaimTokenGranter(chatProperties(staleAfter),
                new ProjectProperties(null, importProperties(importTimeout), null));
    }

    @Test
    void grant_sessionGenerating_usesChatStaleAfterAndSecondPrecision() {
        ClaimTokenGranter granter = granter(Duration.ofMinutes(10), Duration.ofMinutes(5));

        ClaimGrant grant = granter.grant(ClaimDomain.SESSION_GENERATING);

        assertThat(grant.token()).hasSize(36).matches(UUID_PATTERN);
        assertThat(grant.token()).isEqualTo(grant.token().toLowerCase(Locale.ROOT));
        assertThat(grant.grantedAt().getNano()).isZero();
        assertThat(grant.leaseExpiresAt().getNano()).isZero();
        assertThat(Duration.between(grant.grantedAt(), grant.leaseExpiresAt())).isEqualTo(Duration.ofMinutes(10));
    }

    @Test
    void grant_projectImport_usesConfiguredTotalTimeoutPlusGrace() {
        ClaimTokenGranter granter = granter(Duration.ofMinutes(10), Duration.ofMinutes(5));

        ClaimGrant grant = granter.grant(ClaimDomain.PROJECT_IMPORT);

        assertThat(grant.token()).hasSize(36).matches(UUID_PATTERN);
        assertThat(Duration.between(grant.grantedAt(), grant.leaseExpiresAt())).isEqualTo(Duration.ofMinutes(6));
    }

    @Test
    void grant_cleanupDomains_useTenMinuteLease() {
        ClaimTokenGranter granter = granter(Duration.ofMinutes(10), Duration.ofMinutes(5));

        for (ClaimDomain domain : List.of(ClaimDomain.PROJECT_DATA_PURGE, ClaimDomain.FILE_RESOURCE_CLEANUP,
                ClaimDomain.SKILL_STAGING_CLEANUP)) {
            ClaimGrant grant = granter.grant(domain);

            assertThat(grant.token()).hasSize(36).matches(UUID_PATTERN);
            assertThat(grant.grantedAt().getNano()).isZero();
            assertThat(Duration.between(grant.grantedAt(), grant.leaseExpiresAt()))
                    .isEqualTo(Duration.ofMinutes(10));
        }
    }

    @Test
    void grant_consecutiveCalls_issueDistinctTokens() {
        ClaimTokenGranter granter = granter(Duration.ofMinutes(10), Duration.ofMinutes(5));

        ClaimGrant first = granter.grant(ClaimDomain.PROJECT_DATA_PURGE);
        ClaimGrant second = granter.grant(ClaimDomain.PROJECT_DATA_PURGE);

        assertThat(first.token()).isNotEqualTo(second.token());
        assertThat(first.grantedAt()).isNotNull();
        assertThat(second.leaseExpiresAt()).isNotNull();
    }

    @Test
    void grant_nullDomain_isRejected() {
        ClaimTokenGranter granter = granter(Duration.ofMinutes(10), Duration.ofMinutes(5));

        assertThatThrownBy(() -> granter.grant(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void grant_projectImport_followsConfiguredTimeout() {
        ClaimTokenGranter granter = granter(Duration.ofMinutes(10), Duration.ofMinutes(15));

        ClaimGrant grant = granter.grant(ClaimDomain.PROJECT_IMPORT);

        assertThat(Duration.between(grant.grantedAt(), grant.leaseExpiresAt())).isEqualTo(Duration.ofMinutes(16));
    }

    @Test
    void grant_allDomains_coverEveryEnumValue() {
        ClaimTokenGranter granter = granter(Duration.ofMinutes(10), Duration.ofMinutes(5));

        List<ClaimGrant> grants = new ArrayList<>();
        for (ClaimDomain domain : ClaimDomain.values()) {
            grants.add(granter.grant(domain));
        }

        assertThat(grants).hasSize(ClaimDomain.values().length);
        assertThat(grants).allSatisfy(grant -> {
            assertThat(grant.token()).hasSize(36).matches(UUID_PATTERN);
            assertThat(grant.grantedAt()).isNotNull();
            assertThat(grant.leaseExpiresAt()).isAfter(grant.grantedAt());
        });
    }

    @Test
    void grant_defaultProperties_fallBackToDocumentedDefaults() {
        DefaultClaimTokenGranter granter = new DefaultClaimTokenGranter(
                new ChatProperties(null, null, null, null, null, null, null, null),
                new ProjectProperties(null, null, null));

        ClaimGrant session = granter.grant(ClaimDomain.SESSION_GENERATING);
        ClaimGrant projectImport = granter.grant(ClaimDomain.PROJECT_IMPORT);

        assertThat(Duration.between(session.grantedAt(), session.leaseExpiresAt()))
                .isEqualTo(Duration.ofMinutes(10));
        assertThat(Duration.between(projectImport.grantedAt(), projectImport.leaseExpiresAt()))
                .isEqualTo(Duration.ofMinutes(6));
    }

    @Test
    void grant_directImportPropertiesConstructor_isSupported() {
        DefaultClaimTokenGranter granter = new DefaultClaimTokenGranter(
                chatProperties(Duration.ofMinutes(10)), importProperties(Duration.ofMinutes(5)));

        ClaimGrant grant = granter.grant(ClaimDomain.PROJECT_IMPORT);

        assertThat(grant.grantedAt()).isInstanceOf(LocalDateTime.class);
        assertThat(Duration.between(grant.grantedAt(), grant.leaseExpiresAt())).isEqualTo(Duration.ofMinutes(6));
    }
}

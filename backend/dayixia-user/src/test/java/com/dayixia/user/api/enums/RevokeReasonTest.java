package com.dayixia.user.api.enums;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 作废原因枚举的库值映射测试。
 */
class RevokeReasonTest {

    /**
     * sys_auth_token.revoke_reason 列宽。
     */
    private static final int REVOKE_REASON_COLUMN_LENGTH = 32;

    @Test
    void code_matchesDatabaseValues() {
        assertThat(RevokeReason.NONE.code()).isEmpty();
        assertThat(RevokeReason.ROTATE.code()).isEqualTo("ROTATE");
        assertThat(RevokeReason.LOGOUT.code()).isEqualTo("LOGOUT");
        assertThat(RevokeReason.REUSE.code()).isEqualTo("REUSE");
        assertThat(RevokeReason.EXPIRED.code()).isEqualTo("EXPIRED");
        assertThat(RevokeReason.PASSWORD_CHANGED.code()).isEqualTo("PASSWORD_CHANGED");
        assertThat(RevokeReason.DISABLED.code()).isEqualTo("DISABLED");
    }

    @Test
    void ofCode_roundTripsEveryValue() {
        for (RevokeReason reason : RevokeReason.values()) {
            assertThat(RevokeReason.ofCode(reason.code())).isSameAs(reason);
        }
    }

    @Test
    void ofCode_blankOrUnknown_fallsBackToNone() {
        assertThat(RevokeReason.ofCode(null)).isEqualTo(RevokeReason.NONE);
        assertThat(RevokeReason.ofCode("")).isEqualTo(RevokeReason.NONE);
        assertThat(RevokeReason.ofCode("  ")).isEqualTo(RevokeReason.NONE);
        assertThat(RevokeReason.ofCode("LEGACY_UNKNOWN_REASON")).isEqualTo(RevokeReason.NONE);
    }

    @Test
    void code_fitsColumnWidth() {
        for (RevokeReason reason : RevokeReason.values()) {
            assertThat(reason.code().length()).isLessThanOrEqualTo(REVOKE_REASON_COLUMN_LENGTH);
        }
    }
}

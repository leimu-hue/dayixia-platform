package com.dayixia.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * 分页参数归一化口径测试：页码 < 1 取 1，页大小缺省 10 且截断到 1–100。
 */
class PageParamsTest {

    @Test
    void normalize_missingValues_fallsBackToDefaults() {
        assertThat(PageParams.normalize(null, null)).isEqualTo(new PageParams(1, 10));
    }

    @Test
    void normalize_pageBelowOne_clampsToOne() {
        assertThat(PageParams.normalize(0, 20).page()).isEqualTo(1);
        assertThat(PageParams.normalize(-3, 20).page()).isEqualTo(1);
    }

    @Test
    void normalize_sizeOutOfRange_clampsToBoundary() {
        assertThat(PageParams.normalize(2, 0).size()).isEqualTo(1);
        assertThat(PageParams.normalize(2, 101).size()).isEqualTo(100);
        assertThat(PageParams.normalize(2, 9999).size()).isEqualTo(100);
    }

    @Test
    void normalize_validValues_keptAsIs() {
        assertThat(PageParams.normalize(5, 50)).isEqualTo(new PageParams(5, 50));
    }
}

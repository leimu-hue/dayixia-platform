package com.dayixia.ai.skill.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证技能版本保留策略的配置边界。
 */
class SkillVersionPropertiesTest {

    @Test
    void retentionCount_acceptsZeroThroughHundredAndFallsBackOutsideRange() {
        assertThat(new SkillVersionProperties(0).retentionCount()).isZero();
        assertThat(new SkillVersionProperties(100).retentionCount()).isEqualTo(100);
        assertThat(new SkillVersionProperties(-1).retentionCount()).isEqualTo(5);
        assertThat(new SkillVersionProperties(101).retentionCount()).isEqualTo(5);
        assertThat(new SkillVersionProperties(null).retentionCount()).isEqualTo(5);
    }
}

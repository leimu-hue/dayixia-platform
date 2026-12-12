package com.dayixia.ai.skill.api.enums;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 导入链路状态枚举测试：7 态状态机的前置条件、逐项结果与候选解析状态互不混用。
 */
class SkillBatchStatusTest {

    @Test
    void committableCoversOnlySelectableAndPartial() {
        assertThat(Arrays.stream(SkillBatchStatus.values()).filter(SkillBatchStatus::isCommittable))
                .containsExactly(SkillBatchStatus.SELECTABLE, SkillBatchStatus.PARTIAL);
    }

    @Test
    void abandonableCoversPreparingSelectablePartialAndFailed() {
        // PREPARING 必须可放弃：它占着活跃槽位却没有候选，否则只能等超时回收
        assertThat(Arrays.stream(SkillBatchStatus.values()).filter(SkillBatchStatus::isAbandonable))
                .containsExactly(SkillBatchStatus.PREPARING, SkillBatchStatus.SELECTABLE,
                        SkillBatchStatus.PARTIAL, SkillBatchStatus.FAILED);
    }

    @Test
    void activeCoversPreparingSelectableAndPartial() {
        assertThat(Arrays.stream(SkillBatchStatus.values()).filter(SkillBatchStatus::isActive))
                .containsExactly(SkillBatchStatus.PREPARING, SkillBatchStatus.SELECTABLE,
                        SkillBatchStatus.PARTIAL);
    }

    @Test
    void terminalStatesAreNeverCommittableNorActive() {
        for (SkillBatchStatus status : new SkillBatchStatus[]{SkillBatchStatus.COMMITTED,
                SkillBatchStatus.EXPIRED, SkillBatchStatus.ABANDONED, SkillBatchStatus.FAILED}) {
            if (status == SkillBatchStatus.FAILED) {
                // FAILED 只允许放弃，不允许提交
                assertThat(status.isAbandonable()).isTrue();
            } else {
                assertThat(status.isAbandonable()).isFalse();
            }
            assertThat(status.isCommittable()).isFalse();
            assertThat(status.isActive()).isFalse();
        }
    }

    @Test
    void ofCodeRoundTripsAndRejectsUnknownValues() {
        for (SkillBatchStatus status : SkillBatchStatus.values()) {
            assertThat(SkillBatchStatus.ofCode(status.code())).isSameAs(status);
        }
        assertThat(SkillBatchStatus.ofCode(null)).isNull();
        assertThat(SkillBatchStatus.ofCode("CLEANED")).isNull();
    }

    @Test
    void itemStatusUsesEmptyCodeForNeverCommittedAndDistinguishesSuccess() {
        assertThat(SkillBatchItemStatus.NONE.code()).isEmpty();
        assertThat(SkillBatchItemStatus.ofCode("")).isEqualTo(SkillBatchItemStatus.NONE);
        assertThat(SkillBatchItemStatus.ofCode("CREATED")).isEqualTo(SkillBatchItemStatus.CREATED);
        assertThat(SkillBatchItemStatus.ofCode("UNKNOWN")).isNull();

        assertThat(SkillBatchItemStatus.CREATED.isSucceeded()).isTrue();
        assertThat(SkillBatchItemStatus.UPDATED.isSucceeded()).isTrue();
        assertThat(SkillBatchItemStatus.UNCHANGED.isSucceeded()).isTrue();
        assertThat(SkillBatchItemStatus.CONFLICT.isSucceeded()).isFalse();
        assertThat(SkillBatchItemStatus.FAILED.isSucceeded()).isFalse();
        assertThat(SkillBatchItemStatus.NONE.isSucceeded()).isFalse();
    }

    @Test
    void candidateStatusIsIndependentFromBatchStatus() {
        // 候选只有 READY / INVALID 两态，不复用批次 7 态
        assertThat(SkillCandidateStatus.values()).containsExactly(SkillCandidateStatus.READY,
                SkillCandidateStatus.INVALID);
        assertThat(SkillCandidateStatus.ofCode("INVALID")).isEqualTo(SkillCandidateStatus.INVALID);
        assertThat(SkillCandidateStatus.ofCode("PARTIAL")).isNull();
    }
}

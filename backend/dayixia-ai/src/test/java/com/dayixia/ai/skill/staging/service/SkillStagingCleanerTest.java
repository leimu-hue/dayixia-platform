package com.dayixia.ai.skill.staging.service;

import com.dayixia.ai.skill.api.enums.SkillBatchStatus;
import com.dayixia.ai.skill.config.SkillStagingProperties;
import com.dayixia.ai.skill.staging.entity.AiSkillImportBatch;
import com.dayixia.ai.skill.staging.mapper.AiSkillImportBatchMapper;
import com.dayixia.ai.skill.staging.mapper.AiSkillImportCandidateMapper;
import com.dayixia.common.tx.TransactionHelper;
import com.dayixia.fileresource.api.ResourceStore;
import com.dayixia.fileresource.api.enums.CleanupReason;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 暂存回收测试（对应测试计划 2.7）：{@code PREPARING} 超时回收、过期标记与保留期删除。
 *
 * <p>时间条件在应用层按实体时间比较，因此用例只需给出实体时间即可覆盖边界。
 */
@ExtendWith(MockitoExtension.class)
class SkillStagingCleanerTest {

    @Mock
    private AiSkillImportBatchMapper batchMapper;
    @Mock
    private AiSkillImportCandidateMapper candidateMapper;
    @Mock
    private ResourceStore resourceStore;
    private SkillStagingCleaner cleaner;

    private static AiSkillImportBatch batch(String batchId, SkillBatchStatus status, LocalDateTime updateTime,
                                            LocalDateTime expiresAt) {
        AiSkillImportBatch batch = new AiSkillImportBatch();
        batch.setBatchId(batchId);
        batch.setStatus(status);
        batch.setUpdateTime(updateTime);
        batch.setExpiresAt(expiresAt);
        return batch;
    }

    private static TransactionHelper transactionHelper() {
        return new TransactionHelper(mock(PlatformTransactionManager.class)) {
            @Override
            public <T> T executeInTransaction(Supplier<T> action) {
                return action.get();
            }

            @Override
            public void executeInTransactionWithoutResult(Runnable action) {
                action.run();
            }

            @Override
            public <T> T executeInNewTransaction(Supplier<T> action) {
                return action.get();
            }

            @Override
            public void executeInNewTransactionWithoutResult(Runnable action) {
                action.run();
            }
        };
    }

    @BeforeEach
    void setUp() {
        cleaner = new SkillStagingCleaner(batchMapper, candidateMapper,
                new SkillStagingProperties(null, Duration.ofMinutes(10), null, null, null),
                transactionHelper(), resourceStore);
    }

    @Test
    void cleanExpired_isNoOpWhenDisabled() {
        SkillStagingCleaner disabled = new SkillStagingCleaner(batchMapper, candidateMapper,
                new SkillStagingProperties(null, null, null, null, false), transactionHelper(), resourceStore);

        assertThat(disabled.cleanExpired()).isZero();
        verify(batchMapper, never()).selectPreparing();
    }

    @Test
    void recoverPreparing_onlyTouchesTimedOutHalfBatches() {
        LocalDateTime now = LocalDateTime.now();
        AiSkillImportBatch timedOut = batch("aaa", SkillBatchStatus.PREPARING, now.minusMinutes(30), now);
        AiSkillImportBatch fresh = batch("bbb", SkillBatchStatus.PREPARING, now.minusMinutes(1), now);
        when(batchMapper.selectPreparing()).thenReturn(List.of(timedOut, fresh));
        when(batchMapper.selectActive()).thenReturn(List.of());
        // 标记落库后终态包资源登记异步清理
        when(batchMapper.selectEnded())
                .thenReturn(List.of(batch("aaa", SkillBatchStatus.FAILED, now, now)));
        when(batchMapper.markState(eq("aaa"), eq(SkillBatchStatus.FAILED), anyString(), any(), any(), anyLong()))
                .thenReturn(1);

        int recovered = cleaner.cleanExpired();

        assertThat(recovered).isEqualTo(1);
        verify(batchMapper).markState(eq("aaa"), eq(SkillBatchStatus.FAILED),
                eq(SkillStagingService.releasedSlot("aaa")), eq(Set.of(SkillBatchStatus.PREPARING)),
                any(), anyLong());
        verify(resourceStore, never()).delete(any(), any());
    }

    @Test
    void markExpired_skipsPreparingAndNotYetExpired() {
        LocalDateTime now = LocalDateTime.now();
        AiSkillImportBatch expired = batch("aaa", SkillBatchStatus.SELECTABLE, now, now.minusMinutes(1));
        AiSkillImportBatch stillValid = batch("bbb", SkillBatchStatus.SELECTABLE, now, now.plusHours(1));
        AiSkillImportBatch preparing = batch("ccc", SkillBatchStatus.PREPARING, now, now.minusMinutes(1));
        when(batchMapper.selectPreparing()).thenReturn(List.of());
        when(batchMapper.selectActive()).thenReturn(List.of(expired, stillValid, preparing));
        when(batchMapper.selectEnded())
                .thenReturn(List.of(batch("aaa", SkillBatchStatus.EXPIRED, now, now.minusMinutes(1))));
        when(batchMapper.markState(eq("aaa"), eq(SkillBatchStatus.EXPIRED),
                eq(SkillStagingService.releasedSlot("aaa")), any(), any(), anyLong())).thenReturn(1);

        int expiredCount = cleaner.cleanExpired();

        assertThat(expiredCount).isEqualTo(1);
        // 过期标记只改状态；清理任务单独登记终态批次资源
        verify(resourceStore, never()).delete(any(), any());
    }

    @Test
    void purgeAndDeleteEnded_registerResourcesAndDeleteExpiredIndexes() {
        LocalDateTime now = LocalDateTime.now();
        AiSkillImportBatch old = batch("aaa", SkillBatchStatus.COMMITTED, now.minusHours(30), now);
        AiSkillImportBatch recent = batch("bbb", SkillBatchStatus.COMMITTED, now.minusHours(1), now);
        old.setPackageResourceId(17L);
        recent.setPackageResourceId(18L);
        when(batchMapper.selectPreparing()).thenReturn(List.of());
        when(batchMapper.selectActive()).thenReturn(List.of());
        when(batchMapper.selectEnded()).thenReturn(List.of(old, recent));

        int deleted = cleaner.cleanExpired();

        assertThat(deleted).isEqualTo(1);
        verify(candidateMapper).deleteByBatchId("aaa");
        verify(batchMapper).deleteById("aaa");
        // 原始资源异步登记；批次索引仍按 ttl 保留
        verify(resourceStore).delete(17L, CleanupReason.SKILL_PACKAGE);
        verify(resourceStore).delete(18L, CleanupReason.SKILL_PACKAGE);
        verify(candidateMapper, never()).deleteByBatchId("bbb");
    }

    @Test
    void deleteEnded_keepsRowWhenIndexDeleteFails() {
        LocalDateTime now = LocalDateTime.now();
        AiSkillImportBatch old = batch("aaa", SkillBatchStatus.EXPIRED, now.minusHours(30), now);
        when(batchMapper.selectPreparing()).thenReturn(List.of());
        when(batchMapper.selectActive()).thenReturn(List.of());
        when(batchMapper.selectEnded()).thenReturn(List.of(old));
        when(candidateMapper.deleteByBatchId("aaa"))
                .thenThrow(new DataAccessResourceFailureException("db down"));

        int deleted = cleaner.cleanExpired();

        assertThat(deleted).isZero();
        // 索引删除失败只让这批留到下一轮，重试安全
    }

    @Test
    void deleteEnded_keepsRowWhenResourceCleanupCannotBeRegistered() {
        LocalDateTime now = LocalDateTime.now();
        AiSkillImportBatch old = batch("aaa", SkillBatchStatus.EXPIRED, now.minusHours(30), now);
        old.setPackageResourceId(17L);
        when(batchMapper.selectPreparing()).thenReturn(List.of());
        when(batchMapper.selectActive()).thenReturn(List.of());
        when(batchMapper.selectEnded()).thenReturn(List.of(old));
        doThrow(new IllegalStateException("queue unavailable")).when(resourceStore)
                .delete(17L, CleanupReason.SKILL_PACKAGE);

        int deleted = cleaner.cleanExpired();

        assertThat(deleted).isZero();
        // 清理任务入队失败时保留索引记录，下轮重试
        verify(candidateMapper, never()).deleteByBatchId("aaa");
        verify(batchMapper, never()).deleteById("aaa");
    }

    @Test
    void endedStatusesAreLimitedToTerminalOnes() {
        LocalDateTime now = LocalDateTime.now();
        AiSkillImportBatch selectable = batch("aaa", SkillBatchStatus.SELECTABLE, now.minusHours(30), now);
        when(batchMapper.selectPreparing()).thenReturn(List.of());
        when(batchMapper.selectActive()).thenReturn(List.of());
        when(batchMapper.selectEnded()).thenReturn(List.of(selectable));

        assertThat(cleaner.cleanExpired()).isZero();
        verify(batchMapper, never()).deleteById(anyString());
        verify(resourceStore, never()).delete(any(), any());
    }
}

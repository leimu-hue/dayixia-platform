package com.dayixia.ai.skill.staging.service;

import com.dayixia.ai.skill.api.enums.SkillBatchStatus;
import com.dayixia.ai.skill.config.SkillStagingProperties;
import com.dayixia.ai.skill.staging.entity.AiSkillImportBatch;
import com.dayixia.ai.skill.staging.mapper.AiSkillImportBatchMapper;
import com.dayixia.ai.skill.staging.mapper.AiSkillImportCandidateMapper;
import com.dayixia.common.claim.ClaimGrant;
import com.dayixia.common.claim.ClaimTokenGranter;
import com.dayixia.common.enums.ClaimDomain;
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
 * 暂存回收测试（对应测试计划 2.7）：准备到期回收、过期标记、终态清理领取与按凭证删除。
 */
@ExtendWith(MockitoExtension.class)
class SkillStagingCleanerTest {

    private static final String TOKEN = "33333333-3333-3333-3333-333333333333";

    @Mock
    private AiSkillImportBatchMapper batchMapper;
    @Mock
    private AiSkillImportCandidateMapper candidateMapper;
    @Mock
    private ResourceStore resourceStore;
    @Mock
    private ClaimTokenGranter claimTokenGranter;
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
        };
    }

    private ClaimGrant grantAt(LocalDateTime now) {
        return new ClaimGrant(TOKEN, now, now.plusMinutes(70));
    }

    @BeforeEach
    void setUp() {
        cleaner = new SkillStagingCleaner(batchMapper, candidateMapper,
                new SkillStagingProperties(null, Duration.ofMinutes(10), null, null, null),
                transactionHelper(), resourceStore, claimTokenGranter);
    }

    @Test
    void cleanExpired_isNoOpWhenDisabled() {
        SkillStagingCleaner disabled = new SkillStagingCleaner(batchMapper, candidateMapper,
                new SkillStagingProperties(null, null, null, null, false), transactionHelper(), resourceStore,
                claimTokenGranter);

        assertThat(disabled.cleanExpired()).isZero();
        verify(batchMapper, never()).selectPreparing();
        verifyNoInteractions(claimTokenGranter);
    }

    @Test
    void recoverPreparing_onlyTouchesExpiredPrepareBatches() {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        AiSkillImportBatch timedOut = batch("aaa", SkillBatchStatus.PREPARING, now.minusMinutes(30), now);
        timedOut.setPrepareExpiresAt(now.minusSeconds(1));
        AiSkillImportBatch fresh = batch("bbb", SkillBatchStatus.PREPARING, now.minusMinutes(1), now);
        fresh.setPrepareExpiresAt(now.plusMinutes(9));
        when(batchMapper.selectPreparing()).thenReturn(List.of(timedOut, fresh));
        when(batchMapper.selectActive()).thenReturn(List.of());
        when(batchMapper.selectEnded()).thenReturn(List.of());
        when(batchMapper.markState(eq("aaa"), eq(SkillBatchStatus.FAILED), anyString(), any(), any(), anyLong()))
                .thenReturn(1);

        int recovered = cleaner.cleanExpired();

        assertThat(recovered).isEqualTo(1);
        verify(batchMapper).markState(eq("aaa"), eq(SkillBatchStatus.FAILED),
                eq(SkillStagingService.releasedSlot("aaa")), eq(Set.of(SkillBatchStatus.PREPARING)),
                any(), anyLong());
        verify(batchMapper, never()).markState(eq("bbb"), any(), anyString(), any(), any(), anyLong());
        verify(resourceStore, never()).delete(any(), any());
    }

    @Test
    void markExpired_skipsPreparingAndNotYetExpired() {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        AiSkillImportBatch expired = batch("aaa", SkillBatchStatus.SELECTABLE, now, now.minusMinutes(1));
        AiSkillImportBatch stillValid = batch("bbb", SkillBatchStatus.SELECTABLE, now, now.plusHours(1));
        AiSkillImportBatch preparing = batch("ccc", SkillBatchStatus.PREPARING, now, now.minusMinutes(1));
        when(batchMapper.selectPreparing()).thenReturn(List.of());
        when(batchMapper.selectActive()).thenReturn(List.of(expired, stillValid, preparing));
        when(batchMapper.selectEnded()).thenReturn(List.of());
        when(batchMapper.markState(eq("aaa"), eq(SkillBatchStatus.EXPIRED),
                eq(SkillStagingService.releasedSlot("aaa")), any(), any(), anyLong())).thenReturn(1);

        int expiredCount = cleaner.cleanExpired();

        assertThat(expiredCount).isEqualTo(1);
        verify(resourceStore, never()).delete(any(), any());
    }

    @Test
    void purgeAndDeleteEnded_claimsThenRegistersAndDeletesByToken() {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        AiSkillImportBatch old = batch("aaa", SkillBatchStatus.COMMITTED, now.minusHours(30), now);
        AiSkillImportBatch recent = batch("bbb", SkillBatchStatus.COMMITTED, now.minusHours(1), now);
        old.setPackageResourceId(17L);
        recent.setPackageResourceId(18L);
        when(batchMapper.selectPreparing()).thenReturn(List.of());
        when(batchMapper.selectActive()).thenReturn(List.of());
        when(batchMapper.selectEnded()).thenReturn(List.of(old, recent));
        when(claimTokenGranter.grant(ClaimDomain.SKILL_STAGING_CLEANUP)).thenReturn(grantAt(now), grantAt(now));
        when(batchMapper.claimCleanup(eq("aaa"), eq(TOKEN), any(LocalDateTime.class))).thenReturn(1);
        when(batchMapper.claimCleanup(eq("bbb"), eq(TOKEN), any(LocalDateTime.class))).thenReturn(1);
        when(batchMapper.deleteByClaim("aaa", TOKEN)).thenReturn(1);

        int deleted = cleaner.cleanExpired();

        assertThat(deleted).isEqualTo(1);
        verify(candidateMapper).deleteByBatchId("aaa");
        verify(batchMapper).deleteByClaim("aaa", TOKEN);
        verify(resourceStore).delete(17L, CleanupReason.SKILL_PACKAGE);
        verify(resourceStore).delete(18L, CleanupReason.SKILL_PACKAGE);
        verify(candidateMapper, never()).deleteByBatchId("bbb");
        verify(batchMapper).releaseCleanupClaim(eq("aaa"), eq(TOKEN), any(LocalDateTime.class));
        verify(batchMapper).releaseCleanupClaim(eq("bbb"), eq(TOKEN), any(LocalDateTime.class));
    }

    @Test
    void purgeEnded_skipsBatchWhenClaimNotAcquired() {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        AiSkillImportBatch old = batch("aaa", SkillBatchStatus.EXPIRED, now.minusHours(30), now);
        old.setPackageResourceId(17L);
        when(batchMapper.selectPreparing()).thenReturn(List.of());
        when(batchMapper.selectActive()).thenReturn(List.of());
        when(batchMapper.selectEnded()).thenReturn(List.of(old));
        when(claimTokenGranter.grant(ClaimDomain.SKILL_STAGING_CLEANUP)).thenReturn(grantAt(now));
        when(batchMapper.claimCleanup(eq("aaa"), eq(TOKEN), any(LocalDateTime.class))).thenReturn(0);

        assertThat(cleaner.cleanExpired()).isZero();

        verify(resourceStore, never()).delete(any(), any());
        verify(candidateMapper, never()).deleteByBatchId(anyString());
        verify(batchMapper, never()).deleteByClaim(anyString(), anyString());
    }

    @Test
    void deleteEnded_keepsRowWhenIndexDeleteFails() {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        AiSkillImportBatch old = batch("aaa", SkillBatchStatus.EXPIRED, now.minusHours(30), now);
        when(batchMapper.selectPreparing()).thenReturn(List.of());
        when(batchMapper.selectActive()).thenReturn(List.of());
        when(batchMapper.selectEnded()).thenReturn(List.of(old));
        when(claimTokenGranter.grant(ClaimDomain.SKILL_STAGING_CLEANUP)).thenReturn(grantAt(now));
        when(batchMapper.claimCleanup(eq("aaa"), eq(TOKEN), any(LocalDateTime.class))).thenReturn(1);
        when(candidateMapper.deleteByBatchId("aaa"))
                .thenThrow(new DataAccessResourceFailureException("db down"));

        int deleted = cleaner.cleanExpired();

        assertThat(deleted).isZero();
        verify(batchMapper).releaseCleanupClaim(eq("aaa"), eq(TOKEN), any(LocalDateTime.class));
    }

    @Test
    void deleteEnded_rollsBackWhenBatchDeleteByClaimAffectsZero() {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        AiSkillImportBatch old = batch("aaa", SkillBatchStatus.EXPIRED, now.minusHours(30), now);
        when(batchMapper.selectPreparing()).thenReturn(List.of());
        when(batchMapper.selectActive()).thenReturn(List.of());
        when(batchMapper.selectEnded()).thenReturn(List.of(old));
        when(claimTokenGranter.grant(ClaimDomain.SKILL_STAGING_CLEANUP)).thenReturn(grantAt(now));
        when(batchMapper.claimCleanup(eq("aaa"), eq(TOKEN), any(LocalDateTime.class))).thenReturn(1);
        when(batchMapper.deleteByClaim("aaa", TOKEN)).thenReturn(0);

        int deleted = cleaner.cleanExpired();

        assertThat(deleted).isZero();
        verify(candidateMapper).deleteByBatchId("aaa");
        verify(batchMapper).releaseCleanupClaim(eq("aaa"), eq(TOKEN), any(LocalDateTime.class));
    }

    @Test
    void deleteEnded_keepsRowWhenResourceCleanupCannotBeRegistered() {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        AiSkillImportBatch old = batch("aaa", SkillBatchStatus.EXPIRED, now.minusHours(30), now);
        old.setPackageResourceId(17L);
        when(batchMapper.selectPreparing()).thenReturn(List.of());
        when(batchMapper.selectActive()).thenReturn(List.of());
        when(batchMapper.selectEnded()).thenReturn(List.of(old));
        when(claimTokenGranter.grant(ClaimDomain.SKILL_STAGING_CLEANUP)).thenReturn(grantAt(now));
        when(batchMapper.claimCleanup(eq("aaa"), eq(TOKEN), any(LocalDateTime.class))).thenReturn(1);
        doThrow(new IllegalStateException("queue unavailable")).when(resourceStore)
                .delete(17L, CleanupReason.SKILL_PACKAGE);

        int deleted = cleaner.cleanExpired();

        assertThat(deleted).isZero();
        verify(candidateMapper, never()).deleteByBatchId("aaa");
        verify(batchMapper, never()).deleteByClaim(anyString(), anyString());
        verify(batchMapper).releaseCleanupClaim(eq("aaa"), eq(TOKEN), any(LocalDateTime.class));
    }

    @Test
    void endedStatusesAreLimitedToTerminalOnes() {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        AiSkillImportBatch selectable = batch("aaa", SkillBatchStatus.SELECTABLE, now.minusHours(30), now);
        when(batchMapper.selectPreparing()).thenReturn(List.of());
        when(batchMapper.selectActive()).thenReturn(List.of());
        when(batchMapper.selectEnded()).thenReturn(List.of(selectable));

        assertThat(cleaner.cleanExpired()).isZero();
        verify(batchMapper, never()).deleteByClaim(anyString(), anyString());
        verify(resourceStore, never()).delete(any(), any());
    }

    @Test
    void recoverPreparingBoundary_equalsNowIsExpired() {
        LocalDateTime now = LocalDateTime.now().withNano(0).plusSeconds(5);
        AiSkillImportBatch boundary = batch("aaa", SkillBatchStatus.PREPARING, now, now);
        boundary.setPrepareExpiresAt(LocalDateTime.now().withNano(0).minusSeconds(1));
        when(batchMapper.selectPreparing()).thenReturn(List.of(boundary));
        when(batchMapper.selectActive()).thenReturn(List.of());
        when(batchMapper.selectEnded()).thenReturn(List.of());
        when(batchMapper.markState(eq("aaa"), eq(SkillBatchStatus.FAILED), anyString(), any(), any(), anyLong()))
                .thenReturn(1);

        assertThat(cleaner.cleanExpired()).isEqualTo(1);
    }
}

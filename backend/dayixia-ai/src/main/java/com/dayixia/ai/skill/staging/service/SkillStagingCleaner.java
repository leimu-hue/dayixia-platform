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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Set;

/**
 * 批次回收：标记超时/过期批次、登记原始包资源清理，并按保留期删除批次索引。
 *
 * <p>每轮先把超时 {@code PREPARING} 和已过期批次置为终态，再立即为所有终态批次登记原始包资源清理；
 * 批次及候选索引按独立保留期 {@code ttl} 删除。
 *
 * <p>清理登记失败只告警并留到下一轮重试；索引删除仅在登记成功后执行，避免留下没有索引可追踪的资源。
 *
 * <p>本类只提供「执行一轮回收」，不含何时执行的判断；状态更新、清理登记和索引删除均可重入。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SkillStagingCleaner {

    /**
     * 可删除的终态。
     */
    private static final Set<SkillBatchStatus> ENDED = Set.of(SkillBatchStatus.EXPIRED,
            SkillBatchStatus.ABANDONED, SkillBatchStatus.COMMITTED, SkillBatchStatus.FAILED);

    private final AiSkillImportBatchMapper batchMapper;
    private final AiSkillImportCandidateMapper candidateMapper;
    private final SkillStagingProperties properties;
    private final TransactionHelper transactionHelper;
    private final ResourceStore resourceStore;
    private final ClaimTokenGranter claimTokenGranter;

    /**
     * 执行一轮回收：可重复调用，资源清理登记由基础模块保证幂等。
     *
     * @return 本轮回收的批次数
     */
    public int cleanExpired() {
        if (!Boolean.TRUE.equals(properties.cleanupEnabled())) {
            return 0;
        }
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        int recovered = recoverPreparing(now);
        int expired = markExpired(now);
        int deleted = purgeEnded(now);
        if (recovered + expired + deleted > 0) {
            log.info("Skill staging cleanup finished recovered={} expired={} deleted={}", recovered, expired,
                    deleted);
        }
        return recovered + expired + deleted;
    }

    /**
     * 取源或扫描中断留下的半批次：准备到期时间不晚于当前时间即置 {@code FAILED} 并释放槽位；
     * 原始包资源随后由终态批次处理登记清理。
     */
    private int recoverPreparing(LocalDateTime now) {
        int recovered = 0;
        for (AiSkillImportBatch batch : batchMapper.selectPreparing()) {
            LocalDateTime prepareExpiresAt = batch.getPrepareExpiresAt();
            if (prepareExpiresAt == null || prepareExpiresAt.isAfter(now)) {
                continue;
            }
            if (mark(batch, SkillBatchStatus.FAILED, Set.of(SkillBatchStatus.PREPARING), now)) {
                recovered++;
            }
        }
        return recovered;
    }

    /**
     * 过期标记：仍占用槽位的批次置 {@code EXPIRED} 并释放槽位，保留期内仍可查询并返回 42230。
     */
    private int markExpired(LocalDateTime now) {
        int expired = 0;
        for (AiSkillImportBatch batch : batchMapper.selectActive()) {
            if (!batch.isExpiredAt(now) || batch.getStatus() == SkillBatchStatus.PREPARING) {
                continue;
            }
            if (mark(batch, SkillBatchStatus.EXPIRED,
                    Set.of(SkillBatchStatus.SELECTABLE, SkillBatchStatus.PARTIAL), now)) {
                expired++;
            }
        }
        return expired;
    }

    private boolean mark(AiSkillImportBatch batch, SkillBatchStatus target, Set<SkillBatchStatus> from,
                         LocalDateTime now) {
        try {
            int rows = batchMapper.markState(batch.getBatchId(), target,
                    SkillStagingService.releasedSlot(batch.getBatchId()), from, now, 0L);
            return rows > 0;
        } catch (RuntimeException e) {
            log.warn("Failed to mark skill batch batchId={} target={}", batch.getBatchId(), target.code(), e);
            return false;
        }
    }

    /**
     * 终态批次处理：每条按技能暂存清理领域取得统一授予并领取，领取成功后才登记资源清理与删除索引。
     */
    private int purgeEnded(LocalDateTime now) {
        LocalDateTime cutoff = now.minus(properties.ttl());
        int deleted = 0;
        for (AiSkillImportBatch batch : batchMapper.selectEnded()) {
            if (!ENDED.contains(batch.getStatus())) {
                continue;
            }
            ClaimGrant grant = claimTokenGranter.grant(ClaimDomain.SKILL_STAGING_CLEANUP);
            int claimed = batchMapper.claimCleanup(batch.getBatchId(), grant.token(), grant.leaseExpiresAt());
            if (claimed == 0) {
                continue;
            }
            boolean registered = requestResourceCleanup(batch);
            if (registered) {
                if (batch.getUpdateTime() != null && !batch.getUpdateTime().isAfter(cutoff)
                        && deleteRows(batch.getBatchId(), grant.token())) {
                    deleted++;
                }
            }
            releaseCleanupClaim(batch.getBatchId(), grant.token(), now);
        }
        return deleted;
    }

    private boolean deleteRows(String batchId, String token) {
        try {
            transactionHelper.executeInTransactionWithoutResult(() -> {
                candidateMapper.deleteByBatchId(batchId);
                if (batchMapper.deleteByClaim(batchId, token) == 0) {
                    throw new IllegalStateException("skill staging batch ownership lost");
                }
            });
            return true;
        } catch (RuntimeException e) {
            // 数据库删除失败整批回滚，保留原状态等待下次重试
            log.warn("Failed to delete skill staging index batchId={}", batchId, e);
            return false;
        }
    }

    private void releaseCleanupClaim(String batchId, String token, LocalDateTime now) {
        try {
            batchMapper.releaseCleanupClaim(batchId, token, now);
        } catch (RuntimeException e) {
            log.warn("Failed to release skill staging cleanup claim batchId={}", batchId, e);
        }
    }

    private boolean requestResourceCleanup(AiSkillImportBatch batch) {
        Long resourceId = batch.getPackageResourceId();
        if (resourceId == null || resourceId <= 0) {
            return true;
        }
        try {
            resourceStore.delete(resourceId, CleanupReason.SKILL_PACKAGE);
            return true;
        } catch (RuntimeException e) {
            log.warn("Failed to register staged skill package cleanup batchId={}", batch.getBatchId(), e);
            return false;
        }
    }
}

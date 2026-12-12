package com.dayixia.ai.skill.staging.service;

import com.dayixia.ai.skill.api.enums.SkillBatchStatus;
import com.dayixia.ai.skill.config.SkillStagingProperties;
import com.dayixia.ai.skill.staging.entity.AiSkillImportBatch;
import com.dayixia.ai.skill.staging.mapper.AiSkillImportBatchMapper;
import com.dayixia.ai.skill.staging.mapper.AiSkillImportCandidateMapper;
import com.dayixia.ai.skill.staging.storage.LocalStagingStorage;
import com.dayixia.fileresource.api.enums.CleanupReason;
import com.dayixia.fileresource.api.model.ResourceRef;
import com.dayixia.fileresource.api.ResourceStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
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
 *
 * <p>时间条件在应用层按实体时间比较，不在 SQL 里比较：MySQL 与 SQLite 的时间列取值格式不同，
 * 库内比较会得出不同结果；批次数按设计为十到百级，全量加载可接受。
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
    private final TransactionTemplate transactionTemplate;
    private final ResourceStore resourceStore;
    private final LocalStagingStorage storage;

    /**
     * 执行一轮回收：可重复调用，资源清理登记由基础模块保证幂等。
     *
     * @return 本轮回收的批次数
     */
    public int cleanExpired() {
        if (!Boolean.TRUE.equals(properties.cleanupEnabled())) {
            return 0;
        }
        LocalDateTime now = LocalDateTime.now();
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
     * 取源或扫描中断留下的半批次：超过准备超时阈值即置 {@code FAILED} 并释放槽位；
     * 原始包资源随后由终态批次处理登记清理。
     */
    private int recoverPreparing(LocalDateTime now) {
        LocalDateTime cutoff = now.minus(properties.prepareTimeout());
        int recovered = 0;
        for (AiSkillImportBatch batch : batchMapper.selectPreparing()) {
            if (batch.getUpdateTime() == null || !batch.getUpdateTime().isBefore(cutoff)) {
                continue;
            }
            if (mark(batch, SkillBatchStatus.FAILED, Set.of(SkillBatchStatus.PREPARING))) {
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
                    Set.of(SkillBatchStatus.SELECTABLE, SkillBatchStatus.PARTIAL))) {
                expired++;
            }
        }
        return expired;
    }

    private boolean mark(AiSkillImportBatch batch, SkillBatchStatus target, Set<SkillBatchStatus> from) {
        try {
            int rows = batchMapper.markState(batch.getBatchId(), target,
                    SkillStagingService.releasedSlot(batch.getBatchId()), from, LocalDateTime.now(), 0L);
            return rows > 0;
        } catch (RuntimeException e) {
            log.warn("Failed to mark skill batch batchId={} target={}", batch.getBatchId(), target.code(), e);
            return false;
        }
    }

    /**
     * 终态时立即登记原始包清理；批次元数据仍独立保留到 TTL。
     */
    private int purgeEnded(LocalDateTime now) {
        LocalDateTime cutoff = now.minus(properties.ttl());
        int deleted = 0;
        for (AiSkillImportBatch batch : batchMapper.selectEnded()) {
            if (!ENDED.contains(batch.getStatus())) {
                continue;
            }
            if (!deleteTemporaryArchive(batch)) {
                continue;
            }
            if (!requestResourceCleanup(batch)) {
                continue;
            }
            if (batch.getUpdateTime() != null && !batch.getUpdateTime().isAfter(cutoff)
                    && deleteRows(batch.getBatchId())) {
                deleted++;
            }
        }
        return deleted;
    }

    private boolean deleteTemporaryArchive(AiSkillImportBatch batch) {
        try {
            storage.deleteBatch(batch.getBatchId());
            return true;
        } catch (RuntimeException e) {
            log.warn("Failed to delete temporary skill package batchId={}", batch.getBatchId(), e);
            return false;
        }
    }

    private boolean deleteRows(String batchId) {
        try {
            transactionTemplate.executeWithoutResult(status -> {
                candidateMapper.deleteByBatchId(batchId);
                batchMapper.deleteById(batchId);
            });
            return true;
        } catch (RuntimeException e) {
            // 数据库删除失败整批回滚，保留原状态等待下次重试
            log.warn("Failed to delete skill staging index batchId={}", batchId, e);
            return false;
        }
    }

    private boolean requestResourceCleanup(AiSkillImportBatch batch) {
        String ref = batch.getPackageResourceRef();
        if (ref == null || ref.isBlank()) {
            return true;
        }
        try {
            resourceStore.requestDelete(ResourceRef.fromString(ref), CleanupReason.SKILL_PACKAGE);
            return true;
        } catch (RuntimeException e) {
            log.warn("Failed to register staged skill package cleanup batchId={}", batch.getBatchId(), e);
            return false;
        }
    }
}

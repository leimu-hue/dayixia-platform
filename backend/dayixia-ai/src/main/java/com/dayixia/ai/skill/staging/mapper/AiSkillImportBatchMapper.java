package com.dayixia.ai.skill.staging.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.dayixia.ai.skill.api.enums.SkillBatchPurpose;
import com.dayixia.ai.skill.api.enums.SkillBatchStatus;
import com.dayixia.ai.skill.staging.entity.AiSkillImportBatch;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.List;

/**
 * 暂存批次索引数据访问。
 *
 * <p>状态流转一律走条件更新（{@code WHERE batch_id = ? AND status IN (...)}），影响行数为 0 由服务层
 * 按「状态不允许」处理；有效期、超时与保留期在服务层按实体时间比较，不在 SQL 里比较，
 * 避免 MySQL 与 SQLite 的时间列取值格式差异影响判定。
 */
public interface AiSkillImportBatchMapper extends BaseMapper<AiSkillImportBatch> {

    /**
     * 按批次标识与创建者查询，调用方负责把 null 结果按「不存在」处理。
     *
     * @param batchId 批次标识
     * @param ownerId 当前管理员 ID
     * @return 批次；不存在或不属于该管理员时返回 null
     */
    default AiSkillImportBatch selectOwned(String batchId, Long ownerId) {
        return selectOne(Wrappers.<AiSkillImportBatch>lambdaQuery()
                .eq(AiSkillImportBatch::getBatchId, batchId)
                .eq(AiSkillImportBatch::getCreateUserId, ownerId));
    }

    /**
     * 查询某个活跃槽位上的导入批次，按最近操作时间倒序。
     *
     * <p>口径与「占用活跃槽位」一致（{@code PREPARING} / {@code SELECTABLE} / {@code PARTIAL}）：
     * 被挡住的新准备必须在这里看得见，否则界面既不能继续也不能放弃，只能等超时回收。
     *
     * @param activeSlot 活跃槽位值
     * @return 可继续批次，最多一条
     */
    default List<AiSkillImportBatch> selectResumable(String activeSlot) {
        return selectList(Wrappers.<AiSkillImportBatch>lambdaQuery()
                .eq(AiSkillImportBatch::getActiveSlot, activeSlot)
                .eq(AiSkillImportBatch::getPurpose, SkillBatchPurpose.IMPORT)
                .in(AiSkillImportBatch::getStatus, SkillBatchStatus.PREPARING, SkillBatchStatus.SELECTABLE,
                        SkillBatchStatus.PARTIAL)
                .orderByDesc(AiSkillImportBatch::getUpdateTime));
    }

    /**
     * 查询仍占用槽位的批次（清理任务判定过期用）。
     *
     * @return 活跃批次
     */
    default List<AiSkillImportBatch> selectActive() {
        return selectList(new LambdaQueryWrapper<AiSkillImportBatch>()
                .in(AiSkillImportBatch::getStatus, SkillBatchStatus.PREPARING, SkillBatchStatus.SELECTABLE,
                        SkillBatchStatus.PARTIAL));
    }

    /**
     * 查询待回收的半批次（{@code PREPARING}）。
     *
     * @return 准备中批次
     */
    default List<AiSkillImportBatch> selectPreparing() {
        return selectList(new LambdaQueryWrapper<AiSkillImportBatch>()
                .eq(AiSkillImportBatch::getStatus, SkillBatchStatus.PREPARING));
    }

    /**
     * 查询已结束、待按保留期回收的批次。
     *
     * @return {@code EXPIRED} / {@code ABANDONED} / {@code COMMITTED} / {@code FAILED} 批次
     */
    default List<AiSkillImportBatch> selectEnded() {
        return selectList(new LambdaQueryWrapper<AiSkillImportBatch>()
                .in(AiSkillImportBatch::getStatus, SkillBatchStatus.EXPIRED, SkillBatchStatus.ABANDONED,
                        SkillBatchStatus.COMMITTED, SkillBatchStatus.FAILED));
    }

    /**
     * 扫描完成：写入来源与候选统计并置为 {@code SELECTABLE}，只允许从 {@code PREPARING} 流转。
     *
     * @param batchId 批次标识
     * @param patch   待写入的状态、统计与来源字段
     * @return 受影响行数
     */
    default int markSelectable(String batchId, AiSkillImportBatch patch) {
        return update(patch, Wrappers.<AiSkillImportBatch>lambdaUpdate()
                .eq(AiSkillImportBatch::getBatchId, batchId)
                .eq(AiSkillImportBatch::getStatus, SkillBatchStatus.PREPARING));
    }

    /**
     * 条件流转批次状态，同一条更新把活跃槽位改成目标值。
     *
     * @param batchId    批次标识
     * @param target     目标状态
     * @param activeSlot 目标槽位值
     * @param from       允许的起始状态
     * @param now        更新时间
     * @param userId     更新人
     * @return 受影响行数；0 表示状态已变化或批次不存在
     */
    default int markState(String batchId, SkillBatchStatus target, String activeSlot,
                          Collection<SkillBatchStatus> from, LocalDateTime now, Long userId) {
        return update(null, Wrappers.<AiSkillImportBatch>lambdaUpdate()
                .set(AiSkillImportBatch::getStatus, target)
                .set(AiSkillImportBatch::getActiveSlot, activeSlot)
                .set(AiSkillImportBatch::getUpdateTime, now)
                .set(AiSkillImportBatch::getUpdateUserId, userId)
                .eq(AiSkillImportBatch::getBatchId, batchId)
                .in(AiSkillImportBatch::getStatus, from));
    }

    /**
     * 终态批次清理领取：仅更新领取凭证与租约到期时间，不改更新时间，避免影响保留期起算。
     *
     * @param batchId   批次标识
     * @param token     本次统一授予凭证
     * @param expiresAt 本次租约到期时间
     * @return 受影响行数；0 表示已被其他实例有效领取或状态不允许
     */
    default int claimCleanup(String batchId, String token, LocalDateTime expiresAt) {
        LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        return update(null, Wrappers.<AiSkillImportBatch>lambdaUpdate()
                .set(AiSkillImportBatch::getCleanupClaimToken, token)
                .set(AiSkillImportBatch::getCleanupClaimExpiresAt, expiresAt)
                .eq(AiSkillImportBatch::getBatchId, batchId)
                .in(AiSkillImportBatch::getStatus, SkillBatchStatus.EXPIRED, SkillBatchStatus.ABANDONED,
                        SkillBatchStatus.COMMITTED, SkillBatchStatus.FAILED)
                .and(wrapper -> wrapper.eq(AiSkillImportBatch::getCleanupClaimToken, "")
                        .or().le(AiSkillImportBatch::getCleanupClaimExpiresAt, now)));
    }

    /**
     * 按凭证释放终态清理领取：只清空凭证与租约时间，不修改批次更新时间。
     *
     * @param batchId 批次标识
     * @param token   本次统一授予凭证
     * @param now     当前秒级时间
     * @return 受影响行数
     */
    default int releaseCleanupClaim(String batchId, String token, LocalDateTime now) {
        return update(null, Wrappers.<AiSkillImportBatch>lambdaUpdate()
                .set(AiSkillImportBatch::getCleanupClaimToken, "")
                .set(AiSkillImportBatch::getCleanupClaimExpiresAt, now)
                .eq(AiSkillImportBatch::getBatchId, batchId)
                .eq(AiSkillImportBatch::getCleanupClaimToken, token));
    }

    /**
     * 按凭证物理删除终态批次行。
     *
     * @param batchId 批次标识
     * @param token   本次统一授予凭证
     * @return 受影响行数；0 表示凭证已失权或行不存在
     */
    @Delete("DELETE FROM ai_skill_import_batch WHERE batch_id = #{batchId} AND cleanup_claim_token = #{token}")
    int deleteByClaim(@Param("batchId") String batchId, @Param("token") String token);
}

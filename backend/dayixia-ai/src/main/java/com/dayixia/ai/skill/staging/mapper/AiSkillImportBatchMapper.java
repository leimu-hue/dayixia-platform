package com.dayixia.ai.skill.staging.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.dayixia.ai.skill.api.enums.SkillBatchPurpose;
import com.dayixia.ai.skill.api.enums.SkillBatchStatus;
import com.dayixia.ai.skill.staging.entity.AiSkillImportBatch;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * 暂存批次索引数据访问。
 *
 * <p>状态流转一律走条件更新（{@code WHERE batch_id = ? AND status IN (...)}），影响行数为 0 由服务层
 * 按「状态不允许」处理；时间条件（有效期、超时、保留期）在服务层按实体时间比较，不在 SQL 里比较，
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
     * @param batch  待写入的统计与来源字段
     * @param now    更新时间
     * @param userId 更新人
     * @return 受影响行数
     */
    default int markSelectable(AiSkillImportBatch batch, LocalDateTime now, Long userId) {
        return update(null, Wrappers.<AiSkillImportBatch>lambdaUpdate()
                .set(AiSkillImportBatch::getStatus, SkillBatchStatus.SELECTABLE)
                .set(AiSkillImportBatch::getSourceUrl, batch.getSourceUrl())
                .set(AiSkillImportBatch::getSourceRef, batch.getSourceRef())
                .set(AiSkillImportBatch::getScanRoot, batch.getScanRoot())
                .set(AiSkillImportBatch::getPackageResourceRef, batch.getPackageResourceRef())
                .set(AiSkillImportBatch::getArchiveBytes, batch.getArchiveBytes())
                .set(AiSkillImportBatch::getCandidateTotal, batch.getCandidateTotal())
                .set(AiSkillImportBatch::getWarnings, batch.getWarnings())
                .set(AiSkillImportBatch::getUpdateTime, now)
                .set(AiSkillImportBatch::getUpdateUserId, userId)
                .eq(AiSkillImportBatch::getBatchId, batch.getBatchId())
                .eq(AiSkillImportBatch::getStatus, SkillBatchStatus.PREPARING));
    }

    /**
     * 条件流转批次状态，同一条更新把活跃槽位改成目标值。
     *
     * @param batchId     批次标识
     * @param target      目标状态
     * @param activeSlot  目标槽位值
     * @param from        允许的起始状态
     * @param now         更新时间
     * @param userId      更新人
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
}

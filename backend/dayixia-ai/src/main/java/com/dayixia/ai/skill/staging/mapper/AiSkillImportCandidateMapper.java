package com.dayixia.ai.skill.staging.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.dayixia.ai.skill.api.enums.SkillBatchItemStatus;
import com.dayixia.ai.skill.staging.entity.AiSkillImportCandidate;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * 暂存候选索引数据访问。
 *
 * <p>分页按主键升序稳定切片，总数取批次行 {@code candidate_total}，不对本表做 {@code COUNT(*)}；
 * 提交时按 {@code (batch_id, root_path)} 唯一索引直接命中归属校验，越界路径查不到行即拒绝。
 */
public interface AiSkillImportCandidateMapper extends BaseMapper<AiSkillImportCandidate> {

    /**
     * 按批次分页查询候选，按主键升序。
     *
     * @param batchId 批次标识
     * @param page    页码，从 1 起
     * @param size    页大小
     * @return 当前页候选
     */
    default List<AiSkillImportCandidate> selectPageByBatchId(String batchId, int page, int size) {
        IPage<AiSkillImportCandidate> result = selectPage(new Page<>(page, size, false),
                Wrappers.<AiSkillImportCandidate>lambdaQuery()
                        .eq(AiSkillImportCandidate::getBatchId, batchId)
                        .orderByAsc(AiSkillImportCandidate::getId));
        return result.getRecords();
    }

    /**
     * 按批次与候选 ID 集合查询候选，用于提交归属校验与来源路径读取。
     *
     * @param batchId 批次标识
     * @param ids     候选 ID 集合
     * @return 命中的候选
     */
    default List<AiSkillImportCandidate> selectByBatchIdAndIds(String batchId, Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return selectList(Wrappers.<AiSkillImportCandidate>lambdaQuery()
                .eq(AiSkillImportCandidate::getBatchId, batchId)
                .in(AiSkillImportCandidate::getId, ids));
    }

    /**
     * 按批次查询全部候选（重新同步等需要全量判定的场景）。
     *
     * @param batchId 批次标识
     * @return 候选清单，按主键升序
     */
    default List<AiSkillImportCandidate> selectAllByBatchId(String batchId) {
        return selectList(Wrappers.<AiSkillImportCandidate>lambdaQuery()
                .eq(AiSkillImportCandidate::getBatchId, batchId)
                .orderByAsc(AiSkillImportCandidate::getId));
    }

    /**
     * 回写单项提交结果，供部分成功批次刷新页面后定位失败项。
     *
     * @param batchId   批次标识
     * @param id        候选 ID
     * @param result    本次结果
     * @param errorCode 失败码；成功为 0
     * @param now       更新时间
     * @return 受影响行数
     */
    default int updateItemResult(String batchId, Long id, SkillBatchItemStatus result, int errorCode,
                                 LocalDateTime now) {
        return update(null, Wrappers.<AiSkillImportCandidate>lambdaUpdate()
                .set(AiSkillImportCandidate::getLastResult, result)
                .set(AiSkillImportCandidate::getLastErrorCode, errorCode)
                .set(AiSkillImportCandidate::getUpdateTime, now)
                .eq(AiSkillImportCandidate::getBatchId, batchId)
                .eq(AiSkillImportCandidate::getId, id));
    }

    /**
     * 物理删除批次的全部候选行（清理任务用）。
     *
     * @param batchId 批次标识
     * @return 受影响行数
     */
    default int deleteByBatchId(String batchId) {
        return delete(Wrappers.<AiSkillImportCandidate>lambdaQuery()
                .eq(AiSkillImportCandidate::getBatchId, batchId));
    }
}

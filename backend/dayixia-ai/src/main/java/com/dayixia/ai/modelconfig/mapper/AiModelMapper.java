package com.dayixia.ai.modelconfig.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.dayixia.ai.modelconfig.api.enums.Modality;
import com.dayixia.ai.modelconfig.entity.AiModel;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.enums.YesNo;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 模型数据访问。
 *
 * <p>分页、默认模型切换与按通道计数均使用条件构造器并显式指定返回列；
 * 逻辑删除条件由 MyBatis-Plus 自动追加。
 */
public interface AiModelMapper extends BaseMapper<AiModel> {

    private static LambdaQueryWrapper<AiModel> selectColumns() {
        return new LambdaQueryWrapper<AiModel>()
                .select(AiModel::getId, AiModel::getChannelId, AiModel::getModelKey, AiModel::getDisplayName,
                        AiModel::getInputModalities, AiModel::getOutputModalities, AiModel::getTemperature,
                        AiModel::getMaxTokens, AiModel::getExtParams, AiModel::getIsDefault, AiModel::getStatus,
                        AiModel::getSort, AiModel::getCreateTime, AiModel::getUpdateTime);
    }

    /**
     * 按通道、关键字、状态与输出模态分页查询，按排序值、ID 升序。
     *
     * @param page           分页参数
     * @param channelId      通道 ID，可为空
     * @param keyword        模型标识或展示名前缀，可为空
     * @param status         状态筛选，可为空
     * @param outputModality 输出模态筛选，可为空
     * @return 分页结果
     */
    default IPage<AiModel> selectPageByCondition(IPage<AiModel> page, Long channelId, String keyword,
                                                 EnabledStatus status, Modality outputModality) {
        LambdaQueryWrapper<AiModel> wrapper = selectColumns();
        if (channelId != null) {
            wrapper.eq(AiModel::getChannelId, channelId);
        }
        if (status != null) {
            wrapper.eq(AiModel::getStatus, status);
        }
        if (outputModality != null) {
            wrapper.like(AiModel::getOutputModalities, outputModality.name());
        }
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(condition -> condition
                    .likeRight(AiModel::getModelKey, keyword)
                    .or()
                    .likeRight(AiModel::getDisplayName, keyword));
        }
        wrapper.orderByAsc(AiModel::getSort).orderByAsc(AiModel::getId);
        return selectPage(page, wrapper);
    }

    /**
     * 取消除指定模型外的全部默认标记（默认模型切换的“先清后置”第一步）。
     *
     * @param excludeId 保留的模型 ID
     * @return 受影响行数
     */
    default int clearDefault(Long excludeId) {
        AiModel patch = new AiModel();
        patch.setIsDefault(YesNo.NO);
        LambdaUpdateWrapper<AiModel> wrapper = new LambdaUpdateWrapper<AiModel>()
                .eq(AiModel::getIsDefault, YesNo.YES)
                .ne(AiModel::getId, excludeId);
        return update(patch, wrapper);
    }

    /**
     * 批量统计多个通道下未删除模型数量，避免通道列表逐条 count 产生 N+1。
     *
     * @param channelIds 通道 ID 集合
     * @return 通道 ID 到模型数量的映射；无模型的通道不在结果中
     */
    default Map<Long, Integer> countByChannelIds(Collection<Long> channelIds) {
        if (channelIds == null || channelIds.isEmpty()) {
            return Map.of();
        }
        QueryWrapper<AiModel> wrapper = new QueryWrapper<AiModel>()
                .select("channel_id AS channelId", "COUNT(*) AS modelCount")
                .in("channel_id", channelIds)
                .groupBy("channel_id");
        Map<Long, Integer> counts = new HashMap<>();
        for (Map<String, Object> row : selectMaps(wrapper)) {
            Object channelId = row.get("channelId");
            Object modelCount = row.get("modelCount");
            if (channelId instanceof Number id && modelCount instanceof Number count) {
                counts.put(id.longValue(), count.intValue());
            }
        }
        return counts;
    }

    /**
     * 统计通道下未删除模型数量。
     *
     * @param channelId 通道 ID
     * @return 模型数量
     */
    default int countByChannelId(Long channelId) {
        return Math.toIntExact(selectCount(new LambdaQueryWrapper<AiModel>()
                .eq(AiModel::getChannelId, channelId)));
    }

    /**
     * 统计通道下的默认模型数量。
     *
     * @param channelId 通道 ID
     * @return 默认模型数量（0 或 1）
     */
    default long countDefaultByChannelId(Long channelId) {
        return selectCount(new LambdaQueryWrapper<AiModel>()
                .eq(AiModel::getChannelId, channelId)
                .eq(AiModel::getIsDefault, YesNo.YES));
    }

    /**
     * 锁定模型行（无害更新，MySQL 取行锁、SQLite 取写锁）。
     *
     * @param id 模型 ID
     * @return 受影响行数；不存在或已删除返回 0
     */
    @Update("UPDATE ai_model SET sort = sort WHERE id = #{id} AND is_deleted = 0")
    int lockById(@Param("id") Long id);

    /**
     * 锁定通道下的全部未删除模型行（无害更新），用于通道停用前的引用检查。
     *
     * @param channelId 通道 ID
     * @return 受影响行数；通道下无模型返回 0
     */
    @Update("UPDATE ai_model SET sort = sort WHERE channel_id = #{channelId} AND is_deleted = 0")
    int lockByChannelId(@Param("channelId") Long channelId);

    /**
     * 批量查询模型 ID 与展示名。
     *
     * @param ids 模型 ID 集合
     * @return 模型 ID 到展示名的映射；已删除或不存在的模型不在结果中
     */
    default Map<Long, String> selectNamesByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> names = new HashMap<>();
        for (AiModel model : selectList(new LambdaQueryWrapper<AiModel>()
                .select(AiModel::getId, AiModel::getDisplayName)
                .in(AiModel::getId, ids))) {
            names.put(model.getId(), model.getDisplayName());
        }
        return names;
    }

    /**
     * 批量查询模型可用性所需字段。
     *
     * @param ids 模型 ID 集合
     * @return 模型列表；已删除或不存在的模型不在结果中
     */
    default List<AiModel> selectAvailabilityByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapper<AiModel>()
                .select(AiModel::getId, AiModel::getChannelId, AiModel::getDisplayName,
                        AiModel::getStatus, AiModel::getOutputModalities)
                .in(AiModel::getId, ids));
    }

    /**
     * 查询通道下全部未删除模型的 ID。
     *
     * @param channelId 通道 ID
     * @return 模型 ID 列表
     */
    default List<Long> selectIdsByChannelId(Long channelId) {
        return selectList(new LambdaQueryWrapper<AiModel>()
                .select(AiModel::getId)
                .eq(AiModel::getChannelId, channelId))
                .stream()
                .map(AiModel::getId)
                .toList();
    }

    /**
     * 判断同通道下模型标识是否已被占用。
     *
     * @param channelId 通道 ID
     * @param modelKey  厂商模型标识
     * @param excludeId 排除的模型 ID（编辑场景），可为空
     * @return 已占用返回 true
     */
    default boolean existsByChannelIdAndModelKey(Long channelId, String modelKey, Long excludeId) {
        LambdaQueryWrapper<AiModel> wrapper = new LambdaQueryWrapper<AiModel>()
                .eq(AiModel::getChannelId, channelId)
                .eq(AiModel::getModelKey, modelKey);
        if (excludeId != null) {
            wrapper.ne(AiModel::getId, excludeId);
        }
        return selectCount(wrapper) > 0;
    }
}

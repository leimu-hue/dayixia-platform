package com.dayixia.ai.skill.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.common.enums.EnabledStatus;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.List;

/**
 * 技能数据访问。
 *
 * <p>列表与目录查询显式指定返回列并排除 {@code metadata}：分页只读摘要，不访问文件存储；
 * 逻辑删除条件由 MyBatis-Plus 自动追加。
 */
public interface AiSkillMapper extends BaseMapper<AiSkill> {

    private static LambdaQueryWrapper<AiSkill> summaryColumns() {
        return new LambdaQueryWrapper<AiSkill>()
                .select(AiSkill::getId, AiSkill::getName, AiSkill::getDescription, AiSkill::getWhenToUse,
                         AiSkill::getStatus, AiSkill::getSort, AiSkill::getSourceType, AiSkill::getSourceUrl,
                         AiSkill::getFileCount, AiSkill::getTotalSize, AiSkill::getRevision,
                         AiSkill::getCurrentVersionId,
                         AiSkill::getCreateTime, AiSkill::getUpdateTime);
    }

    /**
     * 按关键字、状态、来源分页查询，按排序值、名称升序。
     *
     * @param page       分页参数
     * @param keyword    名称或描述关键字（包含匹配），可为空
     * @param status     状态筛选，可为空
     * @param sourceType 来源筛选，可为空
     * @return 分页结果
     */
    default IPage<AiSkill> selectPageByCondition(IPage<AiSkill> page, String keyword, EnabledStatus status,
                                                 SkillSourceType sourceType) {
        LambdaQueryWrapper<AiSkill> wrapper = summaryColumns();
        if (status != null) {
            wrapper.eq(AiSkill::getStatus, status);
        }
        if (sourceType != null) {
            wrapper.eq(AiSkill::getSourceType, sourceType);
        }
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(condition -> condition
                    .like(AiSkill::getName, keyword)
                    .or()
                    .like(AiSkill::getDescription, keyword));
        }
        wrapper.orderByAsc(AiSkill::getSort).orderByAsc(AiSkill::getName);
        return selectPage(page, wrapper);
    }

    /**
     * 按 ID 查询未删除技能详情，含元数据与入口摘要，不含文件内容。
     *
     * @param id 技能 ID
     * @return 技能；不存在返回 null
     */
    default AiSkill selectDetailById(Long id) {
        return selectOne(new LambdaQueryWrapper<AiSkill>()
                .select(AiSkill::getId, AiSkill::getName, AiSkill::getDescription, AiSkill::getWhenToUse,
                        AiSkill::getMetadata, AiSkill::getStatus, AiSkill::getSort, AiSkill::getSourceType,
                        AiSkill::getSourceUrl, AiSkill::getSourceRef, AiSkill::getSourcePath,
                        AiSkill::getPackageDigest, AiSkill::getResourceId, AiSkill::getEntrySize,
                         AiSkill::getEntrySha256, AiSkill::getFileCount, AiSkill::getTotalSize,
                         AiSkill::getRevision, AiSkill::getCurrentVersionId,
                         AiSkill::getCreateTime, AiSkill::getUpdateTime)
                .eq(AiSkill::getId, id));
    }

    /**
     * 按名称查询未删除技能（名称唯一性判断与运行期加载）。
     *
     * @param name 技能名称
     * @return 技能；不存在返回 null
     */
    default AiSkill selectByName(String name) {
        return selectOne(new LambdaQueryWrapper<AiSkill>()
                .select(AiSkill::getId, AiSkill::getName, AiSkill::getDescription, AiSkill::getWhenToUse,
                         AiSkill::getStatus, AiSkill::getSort, AiSkill::getResourceId, AiSkill::getEntrySize,
                         AiSkill::getEntrySha256, AiSkill::getFileCount, AiSkill::getTotalSize,
                         AiSkill::getRevision, AiSkill::getCurrentVersionId, AiSkill::getSourceType,
                         AiSkill::getSourceUrl, AiSkill::getSourceRef, AiSkill::getSourcePath)
                .eq(AiSkill::getName, name));
    }

    /**
     * 按名称集合查询已启用技能目录，只读名称与描述。
     *
     * @param names 技能名称集合
     * @return 已启用技能，按排序值、名称升序
     */
    default List<AiSkill> selectEnabledByNames(Collection<String> names) {
        return selectList(new LambdaQueryWrapper<AiSkill>()
                .select(AiSkill::getId, AiSkill::getName, AiSkill::getDescription, AiSkill::getSort,
                        AiSkill::getCurrentVersionId)
                .eq(AiSkill::getStatus, EnabledStatus.ENABLED)
                .gt(AiSkill::getCurrentVersionId, 0)
                .in(AiSkill::getName, names)
                .orderByAsc(AiSkill::getSort)
                .orderByAsc(AiSkill::getName));
    }

    /**
     * 按 ID 集合查询未删除技能的 ID、名称与状态。
     *
     * @param ids 技能 ID 集合
     * @return 技能列表；不存在或已删除的 ID 不在结果中
     */
    default List<AiSkill> selectAvailabilityByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return selectList(new LambdaQueryWrapper<AiSkill>()
                .select(AiSkill::getId, AiSkill::getName, AiSkill::getStatus, AiSkill::getCurrentVersionId)
                .in(AiSkill::getId, ids));
    }

    /**
     * 锁定技能行（无害更新，MySQL 取行锁、SQLite 取写锁）。
     *
     * @param id 技能 ID
     * @return 受影响行数；不存在或已删除返回 0
     */
    @Update("UPDATE ai_skill SET sort = sort WHERE id = #{id} AND is_deleted = 0")
    int lockById(@Param("id") Long id);

    default int switchCurrentVersion(AiSkill skill, Long expectedVersionId) {
        return update(null, Wrappers.<AiSkill>lambdaUpdate()
                .eq(AiSkill::getId, skill.getId())
                .eq(AiSkill::getCurrentVersionId, expectedVersionId)
                .set(AiSkill::getCurrentVersionId, skill.getCurrentVersionId())
                .set(AiSkill::getRevision, skill.getRevision())
                .set(AiSkill::getResourceId, skill.getResourceId())
                .set(AiSkill::getPackageDigest, skill.getPackageDigest())
                .set(AiSkill::getEntrySize, skill.getEntrySize())
                .set(AiSkill::getEntrySha256, skill.getEntrySha256())
                .set(AiSkill::getFileCount, skill.getFileCount())
                .set(AiSkill::getTotalSize, skill.getTotalSize())
                .set(AiSkill::getDescription, skill.getDescription())
                .set(AiSkill::getWhenToUse, skill.getWhenToUse())
                .set(AiSkill::getMetadata, skill.getMetadata())
                .set(AiSkill::getSourceType, skill.getSourceType())
                .set(AiSkill::getSourceUrl, skill.getSourceUrl())
                .set(AiSkill::getSourceRef, skill.getSourceRef())
                .set(AiSkill::getSourcePath, skill.getSourcePath())
                .set(AiSkill::getUpdateUserId, skill.getUpdateUserId())
                .set(AiSkill::getUpdateTime, java.time.LocalDateTime.now()));
    }

    @Select("""
            SELECT id, name, description, status, current_version_id, is_deleted
            FROM ai_skill
            WHERE id = #{id}
            """)
    AiSkill selectRawById(@Param("id") Long id);
}

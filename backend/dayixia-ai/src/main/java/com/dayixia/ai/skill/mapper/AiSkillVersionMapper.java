package com.dayixia.ai.skill.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.dayixia.ai.skill.api.enums.SkillVersionStatus;
import com.dayixia.ai.skill.entity.AiSkillVersion;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 技能版本数据访问接口。
 */
public interface AiSkillVersionMapper extends BaseMapper<AiSkillVersion> {

    /**
     * 按技能和可选发布状态分页查询版本，编辑版本排在最前。
     *
     * @param page    分页参数
     * @param skillId 技能 ID
     * @param status  发布状态；为空时不按状态过滤
     * @return 分页版本记录
     */
    default IPage<AiSkillVersion> selectPageBySkill(IPage<AiSkillVersion> page, Long skillId,
                                                    SkillVersionStatus status) {
        LambdaQueryWrapper<AiSkillVersion> query = Wrappers.<AiSkillVersion>lambdaQuery()
                .eq(AiSkillVersion::getSkillId, skillId);
        if (status != null) {
            query.eq(AiSkillVersion::getPublishStatus, status);
        }
        query.last("ORDER BY CASE WHEN revision = 0 THEN 0 ELSE 1 END, revision DESC");
        return selectPage(page, query);
    }

    /**
     * 查询技能的所有未删除版本。
     *
     * @param skillId 技能 ID
     * @return 版本列表
     */
    default List<AiSkillVersion> selectActiveBySkill(Long skillId) {
        return selectList(Wrappers.<AiSkillVersion>lambdaQuery()
                .eq(AiSkillVersion::getSkillId, skillId)
                .orderByDesc(AiSkillVersion::getRevision));
    }

    /**
     * 查询技能当前的编辑版本。
     *
     * @param skillId 技能 ID
     * @return 编辑版本；不存在时返回 null
     */
    default AiSkillVersion selectEditBySkill(Long skillId) {
        return selectOne(Wrappers.<AiSkillVersion>lambdaQuery()
                .eq(AiSkillVersion::getSkillId, skillId)
                .eq(AiSkillVersion::getRevision, 0)
                .eq(AiSkillVersion::getPublishStatus, SkillVersionStatus.EDIT));
    }

    /**
     * 按版本 ID 和技能 ID 查询未删除版本。
     *
     * @param versionId 版本 ID
     * @param skillId   技能 ID
     * @return 版本记录；不存在时返回 null
     */
    default AiSkillVersion selectActiveByIdAndSkill(Long versionId, Long skillId) {
        return selectOne(Wrappers.<AiSkillVersion>lambdaQuery()
                .eq(AiSkillVersion::getId, versionId)
                .eq(AiSkillVersion::getSkillId, skillId));
    }

    /**
     * 按修订号倒序查询技能的已发布版本。
     *
     * @param skillId 技能 ID
     * @return 已发布版本列表
     */
    default List<AiSkillVersion> selectPublishedBySkill(Long skillId) {
        return selectList(Wrappers.<AiSkillVersion>lambdaQuery()
                .eq(AiSkillVersion::getSkillId, skillId)
                .eq(AiSkillVersion::getPublishStatus, SkillVersionStatus.PUBLISHED)
                .orderByDesc(AiSkillVersion::getRevision));
    }

    /**
     * 查询技能已发布版本中的最大修订号。
     *
     * @param skillId 技能 ID
     * @return 最大修订号；没有已发布版本时返回 0
     */
    @Select("""
            SELECT COALESCE(MAX(revision), 0)
            FROM ai_skill_version
            WHERE skill_id = #{skillId} AND revision > 0
            """)
    int selectMaxPublishedRevision(@Param("skillId") Long skillId);

    /**
     * 按 ID 查询版本，包含已逻辑删除的记录。
     *
     * @param versionId 版本 ID
     * @return 版本记录；不存在时返回 null
     */
    @Select("""
                    SELECT id, skill_id, revision, resource_id, package_digest, description_snapshot,
                           when_to_use_snapshot, metadata_snapshot, entry_size, entry_sha256, file_count, total_size,
                           source_type, source_url, source_ref, source_path, publish_status, base_version_id,
                           published_time, published_user_id, publish_note, create_time, update_time,
                           create_user_id, update_user_id, is_deleted
                    FROM ai_skill_version
                    WHERE id = #{versionId}
            """)
    AiSkillVersion selectRawById(@Param("versionId") Long versionId);

    /**
     * 批量查询版本，包含已逻辑删除的记录。
     *
     * @param ids 版本 ID 集合
     * @return 匹配的版本记录
     */
    @Select("""
                    <script>
                    SELECT id, skill_id, revision, resource_id, package_digest, description_snapshot,
                           when_to_use_snapshot, metadata_snapshot, entry_size, entry_sha256, file_count, total_size,
                           source_type, source_url, source_ref, source_path, publish_status, base_version_id,
                           published_time, published_user_id, publish_note, create_time, update_time,
                           create_user_id, update_user_id, is_deleted
                    FROM ai_skill_version
                    WHERE id IN
                    <foreach collection='ids' item='id' open='(' separator=',' close=')'>
                        #{id}
                    </foreach>
                    </script>
            """)
    List<AiSkillVersion> selectRawByIds(@Param("ids") List<Long> ids);

    /**
     * 批量查询技能当前编辑版本的 ID。
     *
     * @param skillIds 技能 ID 集合
     * @return 技能 ID 到编辑版本 ID 的映射
     */
    default Map<Long, Long> selectEditVersionIds(Collection<Long> skillIds) {
        if (skillIds == null || skillIds.isEmpty()) {
            return Map.of();
        }
        return selectList(Wrappers.<AiSkillVersion>lambdaQuery()
                .select(AiSkillVersion::getSkillId, AiSkillVersion::getId)
                .in(AiSkillVersion::getSkillId, skillIds)
                .eq(AiSkillVersion::getRevision, 0)
                .eq(AiSkillVersion::getPublishStatus, SkillVersionStatus.EDIT))
                .stream().collect(Collectors.toMap(AiSkillVersion::getSkillId, AiSkillVersion::getId));
    }

    /**
     * 批量查询技能当前编辑版本的精简行（ID 与资源统计），用于未发布技能展示草稿资源数。
     *
     * @param skillIds 技能 ID 集合
     * @return 技能 ID 到编辑版本行的映射
     */
    default Map<Long, AiSkillVersion> selectEditVersionsBySkillIds(Collection<Long> skillIds) {
        if (skillIds == null || skillIds.isEmpty()) {
            return Map.of();
        }
        return selectList(Wrappers.<AiSkillVersion>lambdaQuery()
                .select(AiSkillVersion::getSkillId, AiSkillVersion::getId,
                        AiSkillVersion::getFileCount, AiSkillVersion::getTotalSize)
                .in(AiSkillVersion::getSkillId, skillIds)
                .eq(AiSkillVersion::getRevision, 0)
                .eq(AiSkillVersion::getPublishStatus, SkillVersionStatus.EDIT))
                .stream().collect(Collectors.toMap(AiSkillVersion::getSkillId, version -> version));
    }
}

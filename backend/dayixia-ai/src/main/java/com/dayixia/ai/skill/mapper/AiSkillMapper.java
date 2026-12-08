package com.dayixia.ai.skill.mapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.common.enums.EnabledStatus;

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
                        AiSkill::getCreateTime, AiSkill::getUpdateTime);
    }

    /**
     * LIKE 通配符转义。
     *
     * <p>转义字符取 {@code !} 而非反斜杠：反斜杠在不同数据库里的字面量含义不一致
     * （MySQL 解释为单字符、SQLite 原样两字符），{@code ESCAPE} 要求单字符时只有前者成立。
     */
    private static String escapeLike(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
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
            String pattern = "%" + escapeLike(keyword.trim()) + "%";
            wrapper.apply("(`name` LIKE {0} ESCAPE '!' OR `description` LIKE {0} ESCAPE '!')", pattern);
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
                        AiSkill::getPackageDigest, AiSkill::getStorageKey, AiSkill::getEntrySize,
                        AiSkill::getEntrySha256, AiSkill::getFileCount, AiSkill::getTotalSize,
                        AiSkill::getRevision, AiSkill::getCreateTime, AiSkill::getUpdateTime)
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
                        AiSkill::getStatus, AiSkill::getSort, AiSkill::getStorageKey, AiSkill::getEntrySize,
                        AiSkill::getEntrySha256, AiSkill::getFileCount, AiSkill::getTotalSize,
                        AiSkill::getRevision)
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
                .select(AiSkill::getId, AiSkill::getName, AiSkill::getDescription)
                .eq(AiSkill::getStatus, EnabledStatus.ENABLED)
                .in(AiSkill::getName, names)
                .orderByAsc(AiSkill::getSort)
                .orderByAsc(AiSkill::getName));
    }

    /**
     * 判断未删除技能名称是否已被占用。
     *
     * @param name 技能名称
     * @return 已占用返回 true
     */
    default boolean existsByName(String name) {
        return selectCount(new LambdaQueryWrapper<AiSkill>().eq(AiSkill::getName, name)) > 0;
    }
}

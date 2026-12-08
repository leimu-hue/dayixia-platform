package com.dayixia.ai.skill.converter;

import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.api.model.SkillCatalogItemVO;
import com.dayixia.ai.skill.api.model.SkillDetailVO;
import com.dayixia.ai.skill.api.model.SkillFileVO;
import com.dayixia.ai.skill.api.model.SkillVO;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.entity.AiSkillFile;
import com.dayixia.ai.skill.support.SkillMetadataCodec;
import com.dayixia.common.enums.EnabledStatus;
import org.mapstruct.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 技能实体与出参转换（MapStruct）。
 *
 * <p>状态与来源在实体中是枚举，出参按 API 文档返回库值；正文由服务层从文件存储读取后传入，
 * 转换器不读数据库、不读文件存储、不做业务校验。
 */
@Mapper(componentModel = "spring", uses = SkillMetadataCodec.class,
        injectionStrategy = InjectionStrategy.CONSTRUCTOR, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface SkillConverter {

    /**
     * 出参时间格式：yyyy-MM-dd HH:mm:ss。
     */
    DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * 实体转技能摘要。
     *
     * @param skill 技能实体
     * @return 技能摘要
     */
    @Mapping(target = "status", source = "status", qualifiedByName = "statusCode")
    @Mapping(target = "sourceType", source = "sourceType", qualifiedByName = "sourceCode")
    @Mapping(target = "createTime", source = "createTime", qualifiedByName = "formatTime")
    @Mapping(target = "updateTime", source = "updateTime", qualifiedByName = "formatTime")
    SkillVO toVO(AiSkill skill);

    /**
     * 实体转技能详情。
     *
     * @param skill   技能实体
     * @param content 指令正文（服务层从文件存储读取）
     * @param files   资源索引
     * @return 技能详情
     */
    @Mapping(target = "content", source = "content")
    @Mapping(target = "files", source = "files")
    @Mapping(target = "metadata", source = "skill.metadata", qualifiedByName = "skillMetadata")
    @Mapping(target = "status", source = "skill.status", qualifiedByName = "statusCode")
    @Mapping(target = "sourceType", source = "skill.sourceType", qualifiedByName = "sourceCode")
    @Mapping(target = "createTime", source = "skill.createTime", qualifiedByName = "formatTime")
    @Mapping(target = "updateTime", source = "skill.updateTime", qualifiedByName = "formatTime")
    SkillDetailVO toDetailVO(AiSkill skill, String content, List<AiSkillFile> files);

    /**
     * 资源索引转出参。
     *
     * @param file 资源索引
     * @return 资源出参
     */
    SkillFileVO toFileVO(AiSkillFile file);

    /**
     * 实体转目录条目（只取名称与描述）。
     *
     * @param skill 技能实体
     * @return 目录条目
     */
    SkillCatalogItemVO toCatalogItem(AiSkill skill);

    @Named("statusCode")
    default Integer statusCode(EnabledStatus status) {
        return status == null ? null : status.code();
    }

    @Named("sourceCode")
    default String sourceCode(SkillSourceType sourceType) {
        return sourceType == null ? null : sourceType.code();
    }

    @Named("formatTime")
    default String formatTime(LocalDateTime time) {
        return time == null ? "" : TIME_FORMATTER.format(time);
    }
}

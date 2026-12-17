package com.dayixia.ai.skill.converter;

import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.api.model.SkillCatalogItemVO;
import com.dayixia.ai.skill.api.model.SkillDetailVO;
import com.dayixia.ai.skill.api.model.SkillFileVO;
import com.dayixia.ai.skill.api.model.SkillVO;
import com.dayixia.ai.skill.domain.SkillPackage;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.entity.AiSkillFile;
import com.dayixia.ai.skill.support.SkillMetadataCodec;
import com.dayixia.common.mapping.MappingSupport;
import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;
import org.mapstruct.ReportingPolicy;

import java.util.List;

/**
 * 技能实体与技能管理、运行时出参之间的转换。
 *
 * <p>技能版本相关转换由 {@link SkillVersionConverter} 负责。
 */
@Mapper(componentModel = "spring", uses = SkillMetadataCodec.class,
        injectionStrategy = InjectionStrategy.CONSTRUCTOR, unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface SkillConverter extends MappingSupport {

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
     * @param content 指令正文（由服务层读取）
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
     * 资源索引实体转出参。
     *
     * @param file 资源索引实体
     * @return 资源出参
     */
    SkillFileVO toFileVO(AiSkillFile file);

    /**
     * 技能实体转目录条目。
     *
     * @param skill 技能实体
     * @return 目录条目
     */
    SkillCatalogItemVO toCatalogItem(AiSkill skill);

    /**
     * 将导入包转换为尚未发布的技能实体。
     *
     * @param pkg 已解析的技能包
     * @return 初始化后的技能实体
     */
    @Mapping(target = "name", source = "pkg.frontmatter.name")
    @Mapping(target = "description", constant = "")
    @Mapping(target = "whenToUse", constant = "")
    @Mapping(target = "metadata", constant = "{}")
    @Mapping(target = "status", constant = "ENABLED")
    @Mapping(target = "sort", constant = "0")
    @Mapping(target = "sourceType", constant = "UPLOAD")
    @Mapping(target = "sourceUrl", constant = "")
    @Mapping(target = "sourceRef", constant = "")
    @Mapping(target = "sourcePath", constant = "")
    @Mapping(target = "resourceId", constant = "0L")
    @Mapping(target = "packageDigest", constant = "")
    @Mapping(target = "entrySize", constant = "0")
    @Mapping(target = "entrySha256", constant = "")
    @Mapping(target = "fileCount", constant = "0")
    @Mapping(target = "totalSize", constant = "0")
    @Mapping(target = "revision", constant = "0")
    @Mapping(target = "currentVersionId", constant = "0L")
    AiSkill toUnpublishedSkill(SkillPackage pkg);

    @Named("sourceCode")
    default String sourceCode(SkillSourceType sourceType) {
        return sourceType == null ? null : sourceType.code();
    }
}

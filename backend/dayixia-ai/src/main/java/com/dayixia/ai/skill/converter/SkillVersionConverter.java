package com.dayixia.ai.skill.converter;

import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.api.enums.SkillVersionStatus;
import com.dayixia.ai.skill.api.model.SkillCatalogItemVO;
import com.dayixia.ai.skill.api.model.SkillPublishedSummary;
import com.dayixia.ai.skill.api.model.SkillVersionDetailVO;
import com.dayixia.ai.skill.api.model.SkillVersionDefinition;
import com.dayixia.ai.skill.api.model.SkillVersionFileVO;
import com.dayixia.ai.skill.api.model.SkillVersionIdentity;
import com.dayixia.ai.skill.api.model.SkillVersionSummaryVO;
import com.dayixia.ai.skill.api.model.SkillVersionVO;
import com.dayixia.ai.skill.domain.SkillPackage;
import com.dayixia.ai.skill.domain.SkillSourcePayload;
import com.dayixia.ai.skill.domain.StoredPackage;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.entity.AiSkillFile;
import com.dayixia.ai.skill.entity.AiSkillVersion;
import com.dayixia.ai.skill.support.SkillDigest;
import com.dayixia.common.mapping.MappingSupport;
import org.mapstruct.BeanMapping;
import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.Named;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 技能版本实体、领域对象与出参之间的转换。
 */
@Mapper(componentModel = "spring", imports = {StandardCharsets.class, SkillDigest.class},
        injectionStrategy = InjectionStrategy.CONSTRUCTOR, unmappedTargetPolicy = org.mapstruct.ReportingPolicy.IGNORE)
public interface SkillVersionConverter extends MappingSupport {

    /**
     * 已发布技能摘要转运行时目录条目。
     *
     * @param summary 已发布技能摘要
     * @return 目录条目
     */
    SkillCatalogItemVO toCatalogItem(SkillPublishedSummary summary);

    /**
     * 技能版本文件信息转资源索引实体。
     *
     * @param skillId 技能 ID
     * @param file    技能版本文件信息
     * @return 资源索引实体
     */
    @Mapping(target = "skillId", source = "skillId")
    @Mapping(target = "path", source = "file.path")
    @Mapping(target = "size", source = "file.size")
    @Mapping(target = "sha256", source = "file.sha256")
    AiSkillFile toSkillFile(Long skillId, SkillVersionFileVO file);

    /**
     * 从明确的字段值创建技能资源索引实体。
     *
     * @param skillId   技能 ID
     * @param versionId 版本 ID
     * @param path      资源相对路径
     * @param size      文件字节数
     * @param sha256    文件 SHA-256 摘要
     * @return 资源索引实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "skillId", source = "skillId")
    @Mapping(target = "versionId", source = "versionId")
    @Mapping(target = "path", source = "path")
    @Mapping(target = "size", source = "size")
    @Mapping(target = "sha256", source = "sha256")
    @Mapping(target = "deleted", constant = "0")
    AiSkillFile toSkillFile(Long skillId, Long versionId, String path, Integer size, String sha256);

    /**
     * 将版本快照中的技能属性复制到技能实体。
     *
     * @param version 技能版本
     * @param skill   待更新的技能实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "resourceId", source = "resourceId")
    @Mapping(target = "packageDigest", source = "packageDigest")
    @Mapping(target = "entrySize", source = "entrySize")
    @Mapping(target = "entrySha256", source = "entrySha256")
    @Mapping(target = "fileCount", source = "fileCount")
    @Mapping(target = "totalSize", source = "totalSize")
    @Mapping(target = "description", source = "descriptionSnapshot")
    @Mapping(target = "whenToUse", source = "whenToUseSnapshot")
    @Mapping(target = "metadata", source = "metadataSnapshot")
    @Mapping(target = "sourceType", source = "sourceType")
    @Mapping(target = "sourceUrl", source = "sourceUrl")
    @Mapping(target = "sourceRef", source = "sourceRef")
    @Mapping(target = "sourcePath", source = "sourcePath")
    void applyVersionSnapshot(AiSkillVersion version, @MappingTarget AiSkill skill);

    /**
     * 将版本来源属性复制到技能实体。
     *
     * @param version 技能版本
     * @param skill   待更新的技能实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "sourceType", source = "sourceType")
    @Mapping(target = "sourceUrl", source = "sourceUrl")
    @Mapping(target = "sourceRef", source = "sourceRef")
    @Mapping(target = "sourcePath", source = "sourcePath")
    void applyVersionSource(AiSkillVersion version, @MappingTarget AiSkill skill);

    /**
     * 根据导入包创建编辑版本。
     *
     * @param skillId       技能 ID
     * @param pkg           已解析的技能包
     * @param source        来源信息
     * @param sourcePath    来源中的技能路径
     * @param digest        技能包摘要
     * @param stored        已保存的资源包信息
     * @param baseVersionId 基础版本 ID
     * @param operatorId    操作人 ID
     * @param now           当前时间
     * @return 新的编辑版本实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "skillId", source = "skillId")
    @Mapping(target = "revision", constant = "0")
    @Mapping(target = "resourceId", source = "stored.resourceId")
    @Mapping(target = "packageDigest", source = "digest")
    @Mapping(target = "descriptionSnapshot", source = "pkg.frontmatter.description")
    @Mapping(target = "whenToUseSnapshot", source = "pkg.frontmatter.whenToUse")
    @Mapping(target = "metadataSnapshot", source = "pkg.frontmatter.metadataJson")
    @Mapping(target = "entrySize", expression = "java(pkg.content().getBytes(StandardCharsets.UTF_8).length)")
    @Mapping(target = "entrySha256", expression = "java(SkillDigest.sha256(pkg.content()))")
    @Mapping(target = "fileCount", source = "stored.fileCount")
    @Mapping(target = "totalSize", source = "stored.totalSize")
    @Mapping(target = "sourceType", source = "source.sourceType")
    @Mapping(target = "sourceUrl", source = "source.sourceUrl")
    @Mapping(target = "sourceRef", source = "source.sourceRef")
    @Mapping(target = "sourcePath", expression = "java(sourcePath == null ? \"\" : sourcePath)")
    @Mapping(target = "publishStatus", constant = "EDIT")
    @Mapping(target = "baseVersionId", expression = "java(baseVersionId == null ? 0L : baseVersionId)")
    @Mapping(target = "publishedUserId", constant = "0L")
    @Mapping(target = "publishedTime", source = "now")
    @Mapping(target = "publishNote", constant = "")
    @Mapping(target = "createUserId", expression = "java(operatorId == null ? 0L : operatorId)")
    @Mapping(target = "updateUserId", expression = "java(operatorId == null ? 0L : operatorId)")
    AiSkillVersion toNewEdit(Long skillId, SkillPackage pkg, SkillSourcePayload source, String sourcePath,
                             String digest, StoredPackage stored, Long baseVersionId, Long operatorId,
                             LocalDateTime now);

    /**
     * 用导入包更新现有编辑版本的内容与来源。
     *
     * @param pkg           已解析的技能包
     * @param source        来源信息
     * @param sourcePath    来源中的技能路径
     * @param digest        技能包摘要
     * @param stored        已保存的资源包信息
     * @param baseVersionId 基础版本 ID
     * @param operatorId    操作人 ID
     * @param version       待更新的编辑版本
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "resourceId", source = "stored.resourceId")
    @Mapping(target = "packageDigest", source = "digest")
    @Mapping(target = "descriptionSnapshot", source = "pkg.frontmatter.description")
    @Mapping(target = "whenToUseSnapshot", source = "pkg.frontmatter.whenToUse")
    @Mapping(target = "metadataSnapshot", source = "pkg.frontmatter.metadataJson")
    @Mapping(target = "entrySize", expression = "java(pkg.content().getBytes(StandardCharsets.UTF_8).length)")
    @Mapping(target = "entrySha256", expression = "java(SkillDigest.sha256(pkg.content()))")
    @Mapping(target = "fileCount", source = "stored.fileCount")
    @Mapping(target = "totalSize", source = "stored.totalSize")
    @Mapping(target = "sourceType", source = "source.sourceType")
    @Mapping(target = "sourceUrl", source = "source.sourceUrl")
    @Mapping(target = "sourceRef", source = "source.sourceRef")
    @Mapping(target = "sourcePath", expression = "java(sourcePath == null ? \"\" : sourcePath)")
    @Mapping(target = "updateUserId", expression = "java(operatorId == null ? 0L : operatorId)")
    @Mapping(target = "baseVersionId", source = "baseVersionId", qualifiedByName = "zeroIfNull")
    void applyImportedPackage(SkillPackage pkg, SkillSourcePayload source, String sourcePath, String digest,
                              StoredPackage stored, Long baseVersionId, Long operatorId,
                              @MappingTarget AiSkillVersion version);

    /**
     * 从已发布版本创建新的编辑版本。
     *
     * @param skillId    技能 ID
     * @param base       已发布基础版本
     * @param stored     已保存的资源包信息
     * @param operatorId 操作人 ID
     * @param now        当前时间
     * @return 新的编辑版本实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "skillId", source = "skillId")
    @Mapping(target = "revision", constant = "0")
    @Mapping(target = "resourceId", source = "stored.resourceId")
    @Mapping(target = "packageDigest", source = "base.packageDigest")
    @Mapping(target = "descriptionSnapshot", source = "base.descriptionSnapshot")
    @Mapping(target = "whenToUseSnapshot", source = "base.whenToUseSnapshot")
    @Mapping(target = "metadataSnapshot", source = "base.metadataSnapshot")
    @Mapping(target = "entrySize", source = "base.entrySize")
    @Mapping(target = "entrySha256", source = "base.entrySha256")
    @Mapping(target = "fileCount", source = "stored.fileCount")
    @Mapping(target = "totalSize", source = "stored.totalSize")
    @Mapping(target = "sourceType", source = "base.sourceType")
    @Mapping(target = "sourceUrl", source = "base.sourceUrl")
    @Mapping(target = "sourceRef", source = "base.sourceRef")
    @Mapping(target = "sourcePath", source = "base.sourcePath")
    @Mapping(target = "publishStatus", constant = "EDIT")
    @Mapping(target = "baseVersionId", source = "base.id")
    @Mapping(target = "publishedUserId", constant = "0L")
    @Mapping(target = "publishedTime", source = "now")
    @Mapping(target = "publishNote", constant = "")
    @Mapping(target = "createUserId", expression = "java(operatorId == null ? 0L : operatorId)")
    @Mapping(target = "updateUserId", expression = "java(operatorId == null ? 0L : operatorId)")
    AiSkillVersion toEditFromVersion(Long skillId, AiSkillVersion base, StoredPackage stored, Long operatorId,
                                     LocalDateTime now);

    /**
     * 将已发布版本内容复制到现有编辑版本。
     *
     * @param base       已发布基础版本
     * @param stored     已保存的资源包信息
     * @param operatorId 操作人 ID
     * @param now        当前时间
     * @param edit       待更新的编辑版本
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "resourceId", source = "stored.resourceId")
    @Mapping(target = "packageDigest", source = "base.packageDigest")
    @Mapping(target = "descriptionSnapshot", source = "base.descriptionSnapshot")
    @Mapping(target = "whenToUseSnapshot", source = "base.whenToUseSnapshot")
    @Mapping(target = "metadataSnapshot", source = "base.metadataSnapshot")
    @Mapping(target = "entrySize", source = "base.entrySize")
    @Mapping(target = "entrySha256", source = "base.entrySha256")
    @Mapping(target = "fileCount", source = "stored.fileCount")
    @Mapping(target = "totalSize", source = "stored.totalSize")
    @Mapping(target = "sourceType", source = "base.sourceType")
    @Mapping(target = "sourceUrl", source = "base.sourceUrl")
    @Mapping(target = "sourceRef", source = "base.sourceRef")
    @Mapping(target = "sourcePath", source = "base.sourcePath")
    @Mapping(target = "baseVersionId", source = "base.id")
    @Mapping(target = "publishedUserId", constant = "0L")
    @Mapping(target = "publishedTime", source = "now")
    @Mapping(target = "publishNote", constant = "")
    @Mapping(target = "updateUserId", expression = "java(operatorId == null ? 0L : operatorId)")
    void applyVersionToEdit(AiSkillVersion base, StoredPackage stored, Long operatorId, LocalDateTime now,
                            @MappingTarget AiSkillVersion edit);

    /**
     * 从技能与版本实体生成版本列表项。
     *
     * @param skill              技能实体
     * @param version            版本实体
     * @param base               基础版本实体；可能为空
     * @param activeSessionCount 固定该版本的活跃会话数
     * @return 版本列表项
     */
    @Mapping(target = "id", source = "version.id")
    @Mapping(target = "revision", source = "version.revision")
    @Mapping(target = "status", source = "version.publishStatus", qualifiedByName = "versionStatusCode")
    @Mapping(target = "current", expression = "java(java.util.Objects.equals(skill.getCurrentVersionId(), version.getId()))")
    @Mapping(target = "description", source = "version.descriptionSnapshot")
    @Mapping(target = "entrySize", source = "version.entrySize")
    @Mapping(target = "fileCount", source = "version.fileCount")
    @Mapping(target = "totalSize", source = "version.totalSize")
    @Mapping(target = "activeSessionCount", source = "activeSessionCount")
    @Mapping(target = "baseVersionId", source = "version.baseVersionId", qualifiedByName = "zeroIfNull")
    @Mapping(target = "baseRevision", source = "base.revision", qualifiedByName = "zeroRevisionIfNull")
    @Mapping(target = "publishNote", source = "version.publishNote")
    @Mapping(target = "publishedTime", source = "version.publishedTime", qualifiedByName = "formatTime")
    @Mapping(target = "createTime", source = "version.createTime", qualifiedByName = "formatTime")
    SkillVersionVO toVersionVO(AiSkill skill, AiSkillVersion version, AiSkillVersion base, Long activeSessionCount);

    /**
     * 从版本实体及已读取内容生成版本详情。
     *
     * @param skill              技能实体
     * @param version            版本实体
     * @param definition         已读取的版本定义
     * @param activeSessionCount 固定该版本的活跃会话数
     * @param baseRevision       基础版本修订号
     * @return 版本详情
     */
    @Mapping(target = "id", source = "version.id")
    @Mapping(target = "skillId", source = "skill.id")
    @Mapping(target = "name", source = "skill.name")
    @Mapping(target = "revision", source = "version.revision")
    @Mapping(target = "status", source = "version.publishStatus", qualifiedByName = "versionStatusCode")
    @Mapping(target = "current", expression = "java(java.util.Objects.equals(skill.getCurrentVersionId(), version.getId()))")
    @Mapping(target = "description", source = "version.descriptionSnapshot")
    @Mapping(target = "whenToUse", source = "version.whenToUseSnapshot")
    @Mapping(target = "metadata", source = "definition.metadata")
    @Mapping(target = "entryContent", source = "definition.entryContent")
    @Mapping(target = "entrySize", source = "version.entrySize")
    @Mapping(target = "entrySha256", source = "version.entrySha256")
    @Mapping(target = "fileCount", source = "version.fileCount")
    @Mapping(target = "totalSize", source = "version.totalSize")
    @Mapping(target = "packageDigest", source = "version.packageDigest")
    @Mapping(target = "sourceType", source = "version.sourceType", qualifiedByName = "sourceCode")
    @Mapping(target = "sourceUrl", source = "version.sourceUrl")
    @Mapping(target = "sourceRef", source = "version.sourceRef")
    @Mapping(target = "sourcePath", source = "version.sourcePath")
    @Mapping(target = "files", source = "definition.files")
    @Mapping(target = "activeSessionCount", source = "activeSessionCount")
    @Mapping(target = "baseVersionId", source = "version.baseVersionId", qualifiedByName = "zeroIfNull")
    @Mapping(target = "baseRevision", source = "baseRevision", qualifiedByName = "zeroRevisionIfNull")
    @Mapping(target = "publishNote", source = "version.publishNote")
    @Mapping(target = "publishedTime", source = "version.publishedTime", qualifiedByName = "formatTime")
    @Mapping(target = "createTime", source = "version.createTime", qualifiedByName = "formatTime")
    SkillVersionDetailVO toVersionDetailVO(AiSkill skill, AiSkillVersion version,
                                           SkillVersionDefinition definition, Long activeSessionCount,
                                           Integer baseRevision);

    /**
     * 从技能与版本实体生成运行时版本定义。
     *
     * @param skill        技能实体
     * @param version      版本实体
     * @param metadata     已解码的元数据
     * @param entryContent 入口文件正文
     * @param files        资源文件摘要
     * @return 运行时版本定义
     */
    @Mapping(target = "skillId", source = "skill.id")
    @Mapping(target = "versionId", source = "version.id")
    @Mapping(target = "skillName", source = "skill.name")
    @Mapping(target = "revision", source = "version.revision")
    @Mapping(target = "description", source = "version.descriptionSnapshot")
    @Mapping(target = "whenToUse", source = "version.whenToUseSnapshot")
    @Mapping(target = "metadata", source = "metadata")
    @Mapping(target = "entryContent", source = "entryContent")
    @Mapping(target = "files", source = "files")
    SkillVersionDefinition toVersionDefinition(AiSkill skill, AiSkillVersion version, Map<String, Object> metadata,
                                               String entryContent, List<SkillVersionFileVO> files);

    /**
     * 从版本实体生成版本对比摘要。
     *
     * @param version 版本实体
     * @return 版本摘要
     */
    @Mapping(target = "id", source = "id")
    @Mapping(target = "revision", source = "revision")
    @Mapping(target = "status", source = "publishStatus", qualifiedByName = "versionStatusCode")
    @Mapping(target = "description", source = "descriptionSnapshot")
    SkillVersionSummaryVO toVersionSummary(AiSkillVersion version);

    /**
     * 从版本实体生成版本身份信息。
     *
     * @param version 版本实体
     * @return 版本身份信息
     */
    @Mapping(target = "id", source = "id")
    @Mapping(target = "skillId", source = "skillId")
    @Mapping(target = "revision", source = "revision")
    @Mapping(target = "status", source = "publishStatus", qualifiedByName = "versionStatusCode")
    @Mapping(target = "deleted", source = "deleted", qualifiedByName = "isDeleted")
    SkillVersionIdentity toVersionIdentity(AiSkillVersion version);

    /**
     * 从技能与版本实体生成已发布技能摘要。
     *
     * @param skill   技能实体
     * @param version 当前已发布版本实体
     * @return 已发布技能摘要
     */
    @Mapping(target = "id", source = "skill.id")
    @Mapping(target = "name", source = "skill.name")
    @Mapping(target = "description", source = "skill.description")
    @Mapping(target = "sort", source = "skill.sort")
    @Mapping(target = "versionId", source = "version.id")
    @Mapping(target = "revision", source = "version.revision")
    SkillPublishedSummary toPublishedSummary(AiSkill skill, AiSkillVersion version);

    /**
     * 资源索引实体转技能版本资源摘要。
     *
     * @param file 资源索引实体
     * @return 资源摘要
     */
    SkillVersionFileVO toVersionFileVO(AiSkillFile file);

    @Named("versionStatusCode")
    default String versionStatusCode(SkillVersionStatus status) {
        return status == null ? null : status.code();
    }

    @Named("zeroIfNull")
    default Long zeroIfNull(Long value) {
        return value == null ? 0L : value;
    }

    @Named("zeroRevisionIfNull")
    default Integer zeroRevisionIfNull(Integer value) {
        return value == null ? 0 : value;
    }

    @Named("isDeleted")
    default boolean isDeleted(Integer deleted) {
        return Integer.valueOf(1).equals(deleted);
    }

    @Named("sourceCode")
    default String sourceCode(SkillSourceType sourceType) {
        return sourceType == null ? null : sourceType.code();
    }
}

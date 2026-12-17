package com.dayixia.ai.skill.staging.converter;

import com.dayixia.ai.skill.api.enums.SkillBatchItemStatus;
import com.dayixia.ai.skill.api.enums.SkillBatchPurpose;
import com.dayixia.ai.skill.api.enums.SkillBatchStatus;
import com.dayixia.ai.skill.api.enums.SkillCandidateStatus;
import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.api.model.SkillBatchCandidateVO;
import com.dayixia.ai.skill.api.model.SkillBatchSummaryVO;
import com.dayixia.ai.skill.api.model.SkillBatchVO;
import com.dayixia.ai.skill.api.model.SkillImportWarningVO;
import com.dayixia.ai.skill.domain.SkillSourcePayload;
import com.dayixia.ai.skill.staging.entity.AiSkillImportBatch;
import com.dayixia.ai.skill.staging.entity.AiSkillImportCandidate;
import com.dayixia.ai.skill.importer.model.SkillAnchor;
import com.dayixia.ai.skill.importer.model.SkillAnchorIndex;
import org.mapstruct.BeanMapping;
import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 暂存批次与候选实体、接口出参之间的转换。
 */
@Mapper(componentModel = "spring", injectionStrategy = InjectionStrategy.CONSTRUCTOR)
public interface SkillStagingConverter {

    /**
     * 创建初始暂存批次实体。
     *
     * @param batchId        批次标识
     * @param purpose        批次用途
     * @param source         来源信息
     * @param sourceFileName 上传文件名；远程来源为空串
     * @param activeSlot     活跃槽位
     * @param warnings       初始警告 JSON
     * @param expiresAt      有效期截止时间
     * @param operatorId     操作人 ID
     * @return 新的批次实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "batchId", source = "batchId")
    @Mapping(target = "purpose", source = "purpose")
    @Mapping(target = "status", constant = "PREPARING")
    @Mapping(target = "sourceType", source = "source.sourceType")
    @Mapping(target = "sourceUrl", source = "source.sourceUrl")
    @Mapping(target = "sourceRef", source = "source.sourceRef")
    @Mapping(target = "scanRoot", source = "source.scanRoot")
    @Mapping(target = "sourceFileName", source = "sourceFileName")
    @Mapping(target = "packageResourceId", constant = "0L")
    @Mapping(target = "activeSlot", source = "activeSlot")
    @Mapping(target = "archiveBytes", constant = "0L")
    @Mapping(target = "candidateTotal", constant = "0")
    @Mapping(target = "warnings", source = "warnings")
    @Mapping(target = "expiresAt", source = "expiresAt")
    @Mapping(target = "createUserId", source = "operatorId")
    @Mapping(target = "updateUserId", source = "operatorId")
    @Mapping(target = "deleted", constant = "0")
    AiSkillImportBatch newBatch(String batchId, SkillBatchPurpose purpose,
                                SkillSourcePayload source, String sourceFileName, String activeSlot, String warnings,
                                LocalDateTime expiresAt, Long operatorId);

    /**
     * 从扫描锚点创建暂存候选实体。
     *
     * @param batch   所属批次
     * @param anchor  技能锚点
     * @return 候选实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "batchId", source = "batch.batchId")
    @Mapping(target = "rootPath", source = "anchor.rootPath")
    @Mapping(target = "sourcePath", source = "anchor.sourcePath")
    @Mapping(target = "skillName", source = "anchor.name")
    @Mapping(target = "fileCount", source = "anchor.fileCount")
    @Mapping(target = "status", source = "anchor.status")
    @Mapping(target = "message", source = "anchor.message")
    AiSkillImportCandidate toCandidate(AiSkillImportBatch batch, SkillAnchor anchor);

    /**
     * 创建批次进入可选状态时使用的局部更新实体。
     *
     * @param batch        原批次
     * @param source       来源信息
     * @param index        候选扫描结果
     * @param archiveBytes 来源包字节数
     * @param warnings     扫描警告 JSON
     * @return 仅包含可选状态更新字段的批次实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "batchId", source = "batch.batchId")
    @Mapping(target = "sourceUrl", source = "source.sourceUrl")
    @Mapping(target = "sourceRef", source = "source.sourceRef")
    @Mapping(target = "scanRoot", source = "source.scanRoot")
    @Mapping(target = "archiveBytes", source = "archiveBytes")
    @Mapping(target = "candidateTotal", expression = "java(index.anchors().size())")
    @Mapping(target = "warnings", source = "warnings")
    @Mapping(target = "packageResourceId", source = "batch.packageResourceId")
    AiSkillImportBatch toSelectablePatch(AiSkillImportBatch batch, SkillSourcePayload source, long archiveBytes,
                                         SkillAnchorIndex index,
                                         String warnings);

    /**
     * 创建批次资源 ID 更新实体。
     *
     * @param batchId           批次标识
     * @param packageResourceId 来源包资源 ID
     * @return 仅包含资源 ID 更新字段的批次实体
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "batchId", source = "batchId")
    @Mapping(target = "packageResourceId", source = "packageResourceId")
    AiSkillImportBatch toPackagePatch(String batchId, Long packageResourceId);

    /**
     * 将候选实体转换为接口出参。
     *
     * @param candidate 候选实体
     * @return 候选出参
     */
    @Mapping(target = "candidateId", expression = "java(String.valueOf(candidate.getId()))")
    @Mapping(target = "path", source = "rootPath")
    @Mapping(target = "name", source = "skillName")
    @Mapping(target = "fileCount", source = "fileCount")
    @Mapping(target = "status", source = "status", qualifiedByName = "candidateStatusCode")
    @Mapping(target = "message", source = "message")
    @Mapping(target = "lastResult", source = "lastResult", qualifiedByName = "lastResultCode")
    @Mapping(target = "lastErrorCode", source = "lastErrorCode")
    SkillBatchCandidateVO toCandidateVO(AiSkillImportCandidate candidate);

    /**
     * 将暂存批次转换为查询出参。
     *
     * @param batch      批次实体
     * @param candidates 当前页候选
     * @param total      候选总数
     * @param page       当前页码
     * @param hidden     当前页未列出的候选数
     * @param expiresAt  ISO 8601 有效期
     * @param warnings   已解码的警告清单
     * @return 批次出参
     */
    @Mapping(target = "batchId", source = "batch.batchId")
    @Mapping(target = "status", source = "batch.status", qualifiedByName = "batchStatusCode")
    @Mapping(target = "sourceType", source = "batch.sourceType", qualifiedByName = "sourceTypeCode")
    @Mapping(target = "sourceFileName", source = "batch.sourceFileName")
    @Mapping(target = "sourceUrl", source = "batch.sourceUrl")
    @Mapping(target = "sourceRef", source = "batch.sourceRef")
    @Mapping(target = "scanRoot", source = "batch.scanRoot")
    @Mapping(target = "expiresAt", source = "expiresAt")
    @Mapping(target = "candidates", source = "candidates")
    @Mapping(target = "candidateTotal", source = "total")
    @Mapping(target = "candidatePage", source = "page")
    @Mapping(target = "hiddenCount", source = "hidden")
    @Mapping(target = "warnings", source = "warnings")
    SkillBatchVO toBatchVO(AiSkillImportBatch batch, List<SkillBatchCandidateVO> candidates, int total, int page,
                           int hidden, String expiresAt, List<SkillImportWarningVO> warnings);

    /**
     * 将暂存批次转换为可继续批次摘要。
     *
     * @param batch      批次实体
     * @param expiresAt  ISO 8601 有效期
     * @param updateTime ISO 8601 最近操作时间
     * @return 批次摘要
     */
    @Mapping(target = "batchId", source = "batch.batchId")
    @Mapping(target = "status", source = "batch.status", qualifiedByName = "batchStatusCode")
    @Mapping(target = "sourceType", source = "batch.sourceType", qualifiedByName = "sourceTypeCode")
    @Mapping(target = "sourceFileName", source = "batch.sourceFileName")
    @Mapping(target = "sourceUrl", source = "batch.sourceUrl")
    @Mapping(target = "sourceRef", source = "batch.sourceRef")
    @Mapping(target = "scanRoot", source = "batch.scanRoot")
    @Mapping(target = "candidateTotal", source = "batch.candidateTotal")
    @Mapping(target = "expiresAt", source = "expiresAt")
    @Mapping(target = "updateTime", source = "updateTime")
    SkillBatchSummaryVO toSummaryVO(AiSkillImportBatch batch, String expiresAt, String updateTime);

    @Named("batchStatusCode")
    default String batchStatusCode(SkillBatchStatus status) {
        return status == null ? null : status.code();
    }

    @Named("candidateStatusCode")
    default String candidateStatusCode(SkillCandidateStatus status) {
        return status == null ? null : status.code();
    }

    @Named("lastResultCode")
    default String lastResultCode(SkillBatchItemStatus status) {
        return status == null ? "" : status.code();
    }

    @Named("sourceTypeCode")
    default String sourceTypeCode(SkillSourceType type) {
        return type == null ? null : type.code();
    }
}

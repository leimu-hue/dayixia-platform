package com.dayixia.ai.skill.staging.service;

import com.dayixia.ai.skill.api.enums.SkillBatchItemStatus;
import com.dayixia.ai.skill.api.enums.SkillBatchStatus;
import com.dayixia.ai.skill.api.model.SkillBatchCommitRequest;
import com.dayixia.ai.skill.api.model.SkillBatchCommitResultVO;
import com.dayixia.ai.skill.api.model.SkillBatchItemResultVO;
import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.ai.skill.domain.SkillPackage;
import com.dayixia.ai.skill.domain.SkillSourcePayload;
import com.dayixia.ai.skill.domain.SkillWriteResult;
import com.dayixia.ai.skill.importer.SkillPackageReader;
import com.dayixia.ai.skill.service.SkillPackageWriter;
import com.dayixia.ai.skill.staging.entity.AiSkillImportBatch;
import com.dayixia.ai.skill.staging.entity.AiSkillImportCandidate;
import com.dayixia.ai.skill.staging.mapper.AiSkillImportCandidateMapper;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.fileresource.api.model.ResourceRef;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 批量提交：校验批次状态与勾选项归属后逐项独立写入，聚合逐项结果。
 *
 * <p>每项使用独立的写入事务（{@link SkillPackageWriter#write}），单项失败只记该项结果，不回滚整批；
 * 运行时异常照常上抛，避免掩盖存储故障。全部成功释放活跃槽位，存在失败项保持占用以便重试，
 * 重试时已成功项按内容摘要比对记为 {@code UNCHANGED}。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SkillBatchCommitService {

    private final SkillStagingService stagingService;
    private final AiSkillImportCandidateMapper candidateMapper;
    private final SkillPackageReader packageReader;
    private final SkillPackageWriter packageWriter;
    private final SkillImportProperties importProperties;
    private final MessageSource messageSource;

    private static List<Long> distinctCandidateIds(List<String> candidateIds) {
        if (candidateIds == null || candidateIds.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "candidateIds");
        }
        Set<Long> distinct = new LinkedHashSet<>();
        for (String candidateId : candidateIds) {
            if (candidateId == null || candidateId.isBlank()) {
                throw new BusinessException(ErrorCode.SKILL_BATCH_PATH_INVALID);
            }
            try {
                long id = Long.parseLong(candidateId);
                if (id <= 0) {
                    throw new BusinessException(ErrorCode.SKILL_BATCH_PATH_INVALID);
                }
                distinct.add(id);
            } catch (NumberFormatException e) {
                throw new BusinessException(ErrorCode.SKILL_BATCH_PATH_INVALID, e);
            }
        }
        return List.copyOf(distinct);
    }

    private static boolean isSucceeded(SkillBatchItemResultVO item) {
        SkillBatchItemStatus status = SkillBatchItemStatus.ofCode(item.status());
        return status != null && status.isSucceeded();
    }

    private static boolean isCandidateFailure(ErrorCode errorCode) {
        return errorCode == ErrorCode.SKILL_NAME_EXISTS
                || errorCode == ErrorCode.DATA_CONFLICT
                || errorCode == ErrorCode.SKILL_PACKAGE_INVALID
                || errorCode == ErrorCode.SKILL_PACKAGE_AMBIGUOUS
                || errorCode == ErrorCode.FILE_SIZE_EXCEEDED;
    }

    /**
     * 批量提交勾选技能。
     *
     * @param batchId    批次标识
     * @param request    勾选项与覆盖开关
     * @param operatorId 当前管理员 ID
     * @return 逐项结果与批次汇总状态
     * @throws BusinessException 批次不存在、已过期、状态不允许、勾选项越界或超过提交上限
     */
    public SkillBatchCommitResultVO commit(String batchId, SkillBatchCommitRequest request, Long operatorId) {
        if (request == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "request");
        }
        List<Long> candidateIds = distinctCandidateIds(request.candidateIds());
        boolean overwrite = Boolean.TRUE.equals(request.overwrite());
        AiSkillImportBatch batch = stagingService.requireCommittable(batchId, operatorId);
        if (candidateIds.size() > importProperties.maxBatchSize()) {
            throw new BusinessException(ErrorCode.SKILL_BATCH_PATH_INVALID);
        }
        Map<Long, AiSkillImportCandidate> candidates = candidates(batchId, candidateIds);
        ResourceRef packageRef = stagingService.packageRefOf(batch);
        SkillSourcePayload source = stagingService.payloadOf(batch);
        List<SkillBatchItemResultVO> items = new ArrayList<>(candidateIds.size());
        for (Long candidateId : candidateIds) {
            SkillBatchItemResultVO item = commitOne(packageRef, source, candidates.get(candidateId), overwrite);
            items.add(item);
            writeBack(batchId, item);
        }
        int failed = (int) items.stream().filter(item -> !isSucceeded(item)).count();
        boolean allSucceeded = failed == 0;
        stagingService.markCommitResult(batch, allSucceeded, operatorId);
        log.info("Skill batch committed batchId={} total={} failed={}", batchId, items.size(), failed);
        return new SkillBatchCommitResultVO(batchId,
                allSucceeded ? SkillBatchStatus.COMMITTED.code() : SkillBatchStatus.PARTIAL.code(),
                items.size(), items.size() - failed, failed, List.copyOf(items));
    }

    private Map<Long, AiSkillImportCandidate> candidates(String batchId, List<Long> candidateIds) {
        List<AiSkillImportCandidate> rows = candidateMapper.selectByBatchIdAndIds(batchId, candidateIds);
        Map<Long, AiSkillImportCandidate> byId = rows.stream()
                .collect(Collectors.toMap(AiSkillImportCandidate::getId, Function.identity(),
                        (existing, duplicate) -> existing));
        if (byId.size() != candidateIds.size()) {
            throw new BusinessException(ErrorCode.SKILL_BATCH_PATH_INVALID);
        }
        return byId;
    }

    /**
     * 单项写入：物化 → 写入正式存储与索引，只捕获业务异常作为该项结果。
     */
    private SkillBatchItemResultVO commitOne(ResourceRef packageRef, SkillSourcePayload source,
                                             AiSkillImportCandidate candidate, boolean overwrite) {
        String path = candidate.getRootPath();
        String candidateId = String.valueOf(candidate.getId());
        try {
            // 物化按来源内完整路径裁剪，与重新同步同一坐标：批次扫描根与剥包装步骤都不影响它
            SkillPackage pkg = packageReader.read(packageRef, candidate.getSourcePath());
            SkillWriteResult result = packageWriter.write(pkg, source, candidate.getSourcePath(), overwrite);
            return new SkillBatchItemResultVO(candidateId, path, pkg.frontmatter().name(), result.itemStatus().code(),
                    result.skill(), 0, "", result.warnings());
        } catch (BusinessException e) {
            if (!isCandidateFailure(e.getErrorCode())) {
                throw e;
            }
            SkillBatchItemStatus status = e.getErrorCode() == ErrorCode.SKILL_NAME_EXISTS
                    || e.getErrorCode() == ErrorCode.DATA_CONFLICT
                    ? SkillBatchItemStatus.CONFLICT
                    : SkillBatchItemStatus.FAILED;
            log.info("Skill batch item rejected batchId={} path={} errorCode={}", candidate.getBatchId(), path,
                    e.getErrorCode().getCode());
            return new SkillBatchItemResultVO(candidateId, path, candidate.getSkillName(), status.code(), null,
                    e.getErrorCode().getCode(), message(e), List.of());
        }
    }

    private String message(BusinessException e) {
        return messageSource.getMessage(e.getErrorCode().name(), e.getArgs(), e.getErrorCode().name(),
                LocaleContextHolder.getLocale());
    }

    private void writeBack(String batchId, SkillBatchItemResultVO item) {
        SkillBatchItemStatus status = SkillBatchItemStatus.ofCode(item.status());
        candidateMapper.updateItemResult(batchId, Long.parseLong(item.candidateId()),
                status == null ? SkillBatchItemStatus.FAILED : status, item.errorCode(), LocalDateTime.now());
    }
}

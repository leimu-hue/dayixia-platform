package com.dayixia.ai.skill.staging.service;

import com.dayixia.ai.skill.api.enums.SkillBatchPurpose;
import com.dayixia.ai.skill.api.enums.SkillBatchStatus;
import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.api.model.SkillBatchCandidateVO;
import com.dayixia.ai.skill.api.model.SkillBatchSummaryVO;
import com.dayixia.ai.skill.api.model.SkillBatchVO;
import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.ai.skill.config.SkillStagingProperties;
import com.dayixia.ai.skill.config.SkillStorageProperties;
import com.dayixia.ai.skill.domain.SkillSourceCommand;
import com.dayixia.ai.skill.domain.SkillSourceDownload;
import com.dayixia.ai.skill.domain.SkillSourceLocation;
import com.dayixia.ai.skill.domain.SkillSourcePayload;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.importer.SkillAnchorScanner;
import com.dayixia.ai.skill.importer.SkillArchive;
import com.dayixia.ai.skill.importer.SkillPaths;
import com.dayixia.ai.skill.importer.SkillSourceLocator;
import com.dayixia.ai.skill.importer.model.SkillAnchor;
import com.dayixia.ai.skill.importer.model.SkillAnchorIndex;
import com.dayixia.ai.skill.importer.source.SkillSourceStrategy;
import com.dayixia.ai.skill.importer.source.SkillSourceStrategyRegistry;
import com.dayixia.ai.skill.staging.entity.AiSkillImportBatch;
import com.dayixia.ai.skill.staging.entity.AiSkillImportCandidate;
import com.dayixia.ai.skill.staging.mapper.AiSkillImportBatchMapper;
import com.dayixia.ai.skill.staging.mapper.AiSkillImportCandidateMapper;
import com.dayixia.ai.skill.support.SkillWarningCodec;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.fileresource.api.ResourceStore;
import com.dayixia.fileresource.api.enums.CleanupReason;
import com.dayixia.fileresource.api.model.ResourceDraft;
import com.dayixia.fileresource.api.model.ResourceMetadata;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * 暂存批次生命周期：创建、取源落盘、锚点扫描、查询、放弃与提交前置校验。
 *
 * <p>批次状态一律走条件更新，状态不允许时按 42231 拒绝；同一管理员最多一个活跃 {@code IMPORT} 批次，
 * 由 {@code uk_batch_active_slot} 原子裁决，冲突映射 42233。取源、扫描与候选写入不在同一个事务内：
 * 半批次由 {@code PREPARING} 超时回收，不长期占用槽位。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SkillStagingService {

    /**
     * 活跃槽位前缀：占用。
     */
    public static final String SLOT_OWNER_PREFIX = "owner:";
    /**
     * 活跃槽位前缀：已释放。
     */
    public static final String SLOT_RELEASED_PREFIX = "released:";
    /**
     * 活跃槽位前缀：重新同步的一次性批次，不占槽。
     */
    public static final String SLOT_RESYNC_PREFIX = "resync:";
    /**
     * 单页候选数的请求硬上限（配置项另行回落）。
     */
    private static final int REQUESTED_SIZE_LIMIT = 50;
    /**
     * 出参时间格式（ISO 8601，带偏移）。
     */
    private static final DateTimeFormatter ISO_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    private final AiSkillImportBatchMapper batchMapper;
    private final AiSkillImportCandidateMapper candidateMapper;
    private final SkillSourceStrategyRegistry strategyRegistry;
    private final SkillSourceLocator locator;
    private final SkillAnchorScanner anchorScanner;
    private final SkillStagingQuota stagingQuota;
    private final SkillStorageProperties storageProperties;
    private final SkillImportProperties importProperties;
    private final SkillStagingProperties stagingProperties;
    private final SkillWarningCodec warningCodec;
    private final ResourceStore resourceStore;

    /**
     * 活跃槽位值。
     *
     * @param operatorId 管理员 ID
     * @return {@code owner:<用户ID>}
     */
    public static String ownerSlot(Long operatorId) {
        return SLOT_OWNER_PREFIX + operatorId;
    }

    /**
     * 已释放槽位值。
     *
     * @param batchId 批次标识
     * @return {@code released:<批次ID>}
     */
    public static String releasedSlot(String batchId) {
        return SLOT_RELEASED_PREFIX + batchId;
    }

    private static SkillBatchCandidateVO candidateOf(AiSkillImportCandidate candidate) {
        String lastResult = candidate.getLastResult() == null ? "" : candidate.getLastResult().code();
        return new SkillBatchCandidateVO(String.valueOf(candidate.getId()), candidate.getRootPath(), candidate.getSkillName(),
                candidate.getFileCount(), candidate.getStatus().code(), candidate.getMessage(), lastResult,
                candidate.getLastErrorCode());
    }

    private static int pageNumber(int candidatePage, int total, int size) {
        int page = Math.max(candidatePage, 1);
        if (total == 0) {
            return 1;
        }
        int lastPage = (total + size - 1) / size;
        return Math.min(page, lastPage);
    }

    private static Long requireOperator(Long operatorId) {
        if (operatorId == null || operatorId <= 0) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "operatorId");
        }
        return operatorId;
    }

    private static String newBatchId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static String iso(LocalDateTime time) {
        return time == null ? "" : ISO_FORMATTER.format(time.atZone(ZoneId.systemDefault()));
    }

    /**
     * 准备导入：建立批次、流式落盘来源、扫描锚点并写入候选索引。
     *
     * @param command    来源命令（上传文件或远程地址 / 版本标识 / 来源内子目录）
     * @param operatorId 当前管理员 ID
     * @return 准备结果（首页候选、候选总数与有效期）
     * @throws BusinessException 已有未完成批次、来源不可用、体积或暂存容量超限、包不合法
     */
    public SkillBatchVO prepare(SkillSourceCommand command, Long operatorId) {
        Long operator = requireOperator(operatorId);
        SkillSourcePayload source = sourceOf(command);
        AiSkillImportBatch batch = newBatch(newBatchId(), SkillBatchPurpose.IMPORT, source, operator,
                ownerSlot(operator));
        if (command.file() != null) {
            batch.setSourceFileName(SkillPaths.sanitizeFileName(command.file().getOriginalFilename()));
        }
        stagingQuota.reserve(batch.getBatchId(), importProperties.maxPackageSize().toBytes());
        try {
            insert(batch);
        } catch (RuntimeException e) {
            stagingQuota.release(batch.getBatchId());
            throw e;
        }
        try {
            SkillSourceStrategy strategy = strategyRegistry.get(source.sourceType());
            ResourceDraft draft = beginPackageDraft();
            SkillSourceDownload download = fetchAndCommit(draft, output -> strategy.fetch(command, output));
            persistPackageId(batch, draft.resourceId());
            SkillAnchorIndex index = scan(draft.resourceId(), download, source);
            writeCandidates(batch, index, operator);
            markSelectable(batch, source, index, download.bytes(), operator);
            log.info("Skill batch prepared batchId={} source={} candidates={}", batch.getBatchId(),
                    source.sourceType().code(), index.anchors().size());
            return get(batch.getBatchId(), 1, null, operator);
        } catch (RuntimeException e) {
            failQuietly(batch, e);
            throw e;
        } finally {
            stagingQuota.release(batch.getBatchId());
        }
    }

    /**
     * 查询批次与候选清单；跨管理员的批次按不存在处理。
     *
     * @param batchId       批次标识
     * @param candidatePage 候选页码，从 1 起
     * @param candidateSize 单页候选数，缺省由配置决定
     * @param operatorId    当前管理员 ID
     * @return 批次状态与候选清单
     * @throws BusinessException 批次不存在或已过期
     */
    public SkillBatchVO get(String batchId, int candidatePage, Integer candidateSize, Long operatorId) {
        AiSkillImportBatch batch = batchMapper.selectOwned(batchId, requireOperator(operatorId));
        if (batch == null) {
            throw new BusinessException(ErrorCode.SKILL_BATCH_NOT_FOUND);
        }
        if (batch.getStatus() == SkillBatchStatus.EXPIRED) {
            throw new BusinessException(ErrorCode.SKILL_BATCH_EXPIRED);
        }
        if (batch.getStatus().isActive() && batch.isExpiredAt(LocalDateTime.now())) {
            throw new BusinessException(ErrorCode.SKILL_BATCH_EXPIRED);
        }
        return buildVO(batch, candidatePage, candidateSize);
    }

    /**
     * 查询当前管理员可继续的导入批次，最多一条。
     *
     * <p>口径等于「占用活跃槽位」：{@code PREPARING} 一并返回。挡住新准备的那个批次必须在界面上看得见，
     * 否则用户既不能继续也不能放弃，只能干等超时回收。
     *
     * @param operatorId 当前管理员 ID
     * @return 可继续批次摘要，无则空清单
     */
    public List<SkillBatchSummaryVO> listResumable(Long operatorId) {
        LocalDateTime now = LocalDateTime.now();
        return batchMapper.selectResumable(ownerSlot(requireOperator(operatorId))).stream()
                .filter(batch -> !batch.isExpiredAt(now))
                .map(this::summaryOf)
                .toList();
    }

    /**
     * 放弃未提交的准备结果：置 {@code ABANDONED}，已写入平台的技能不受影响。
     *
     * <p>{@code PREPARING} 也允许放弃：它占着活跃槽位却没有候选，继续无从谈起，不给放弃就只能等超时回收。
     *
     * <p>本方法只改状态，不碰文件系统：删目录是纯 I/O，大包（单批上限 200MB）可能要几百毫秒到几秒，
     * 放进来只会拉长接口响应；{@code PREPARING} 取源或扫描线程可能仍在读该目录，立即删还会与读文件的
     * 线程相撞。暂存内容由清理任务按终态回收，最坏延迟一个巡检周期（默认 5 分钟），期间磁盘占用由
     * {@code max-total-bytes} 兜住。
     *
     * @param batchId    批次标识
     * @param operatorId 当前管理员 ID
     * @throws BusinessException 批次不存在或状态不允许放弃
     */
    @Transactional
    public void abandon(String batchId, Long operatorId) {
        Long operator = requireOperator(operatorId);
        AiSkillImportBatch batch = batchMapper.selectOwned(batchId, operator);
        if (batch == null) {
            throw new BusinessException(ErrorCode.SKILL_BATCH_NOT_FOUND);
        }
        if (!batch.getStatus().isAbandonable()) {
            throw new BusinessException(ErrorCode.SKILL_BATCH_STATE_INVALID);
        }
        // 状态条件写在 WHERE 里：查询与更新之间扫描线程可能已推进状态，交给条件更新原子裁决
        int rows = batchMapper.markState(batchId, SkillBatchStatus.ABANDONED, releasedSlot(batchId),
                Set.of(SkillBatchStatus.PREPARING, SkillBatchStatus.SELECTABLE, SkillBatchStatus.PARTIAL,
                        SkillBatchStatus.FAILED),
                LocalDateTime.now(), operator);
        if (rows == 0) {
            throw new BusinessException(ErrorCode.SKILL_BATCH_STATE_INVALID);
        }
        requestPackageCleanup(batch);
    }

    /**
     * 建立重新同步的一次性批次并取源落盘：写 {@code resync:<批次ID>} 不占活跃槽位。
     *
     * @param skill      待同步技能
     * @param operatorId 当前管理员 ID
     * @return 暂存来源（批次标识、来源包路径、来源元数据、下载文件名）
     * @throws BusinessException 取源失败或超过体积上限
     */
    public StagedSource stageResync(AiSkill skill, Long operatorId) {
        Long operator = requireOperator(operatorId);
        String batchId = newBatchId();
        SkillSourcePayload source = new SkillSourcePayload(skill.getSourceType(), skill.getSourceUrl(),
                skill.getSourceRef(), "");
        AiSkillImportBatch batch = newBatch(batchId, SkillBatchPurpose.RESYNC, source, operator,
                SLOT_RESYNC_PREFIX + batchId);
        stagingQuota.reserve(batchId, importProperties.maxPackageSize().toBytes());
        try {
            insert(batch);
        } catch (RuntimeException e) {
            stagingQuota.release(batchId);
            throw e;
        }
        try {
            SkillSourceStrategy strategy = strategyRegistry.get(source.sourceType());
            ResourceDraft draft = beginPackageDraft();
            SkillSourceDownload download = fetchAndCommit(draft, output -> strategy.resync(skill, output));
            persistPackageId(batch, draft.resourceId());
            requireAnchorNamed(draft.resourceId(), download.fileName());
            return new StagedSource(batchId, draft.resourceId(), source,
                    download.fileName());
        } catch (RuntimeException e) {
            failQuietly(batch, e);
            throw e;
        } finally {
            stagingQuota.release(batchId);
        }
    }

    /**
     * 结束一次性重新同步批次：置 {@code ABANDONED}，暂存目录交给清理任务回收，失败只记日志。
     *
     * @param batchId 批次标识
     */
    @Transactional
    public void discardResync(String batchId) {
        try {
            int rows = batchMapper.markState(batchId, SkillBatchStatus.ABANDONED, releasedSlot(batchId),
                    Set.of(SkillBatchStatus.PREPARING, SkillBatchStatus.SELECTABLE, SkillBatchStatus.PARTIAL),
                    LocalDateTime.now(), 0L);
            if (rows > 0) {
                AiSkillImportBatch batch = batchMapper.selectById(batchId);
                requestPackageCleanup(batch);
            }
        } catch (RuntimeException e) {
            log.warn("Failed to close resync batch batchId={}", batchId, e);
        }
    }

    /**
     * 提交前置校验：批次归属、状态与有效期。
     *
     * @param batchId    批次标识
     * @param operatorId 当前管理员 ID
     * @return 可提交批次
     * @throws BusinessException 批次不存在、已过期或状态不允许提交
     */
    public AiSkillImportBatch requireCommittable(String batchId, Long operatorId) {
        AiSkillImportBatch batch = batchMapper.selectOwned(batchId, requireOperator(operatorId));
        if (batch == null) {
            throw new BusinessException(ErrorCode.SKILL_BATCH_NOT_FOUND);
        }
        if (batch.getStatus() == SkillBatchStatus.EXPIRED
                || (batch.getStatus().isActive() && batch.isExpiredAt(LocalDateTime.now()))) {
            throw new BusinessException(ErrorCode.SKILL_BATCH_EXPIRED);
        }
        if (!batch.getStatus().isCommittable()) {
            throw new BusinessException(ErrorCode.SKILL_BATCH_STATE_INVALID);
        }
        return batch;
    }

    /**
     * 回写提交后的批次状态：全部成功释放活跃槽位，存在失败项保持占用便于重试。
     *
     * @param batch        批次
     * @param allSucceeded 是否全部成功
     * @param operatorId   当前管理员 ID
     */
    @Transactional
    public void markCommitResult(AiSkillImportBatch batch, boolean allSucceeded, Long operatorId) {
        SkillBatchStatus target = allSucceeded ? SkillBatchStatus.COMMITTED : SkillBatchStatus.PARTIAL;
        String slot = allSucceeded ? releasedSlot(batch.getBatchId()) : ownerSlot(batch.getCreateUserId());
        int rows = batchMapper.markState(batch.getBatchId(), target, slot,
                Set.of(SkillBatchStatus.SELECTABLE, SkillBatchStatus.PARTIAL), LocalDateTime.now(), operatorId);
        if (rows == 0) {
            // 并发提交或已被清理：逐项结果已落库，这里只记录，不回滚已成功写入的技能
            log.warn("Skill batch state changed before commit result batchId={} target={}", batch.getBatchId(),
                    target.code());
        }
        if (allSucceeded && rows > 0) {
            requestPackageCleanup(batch);
        }
    }

    /**
     * 批次来源包路径。
     *
     * @param batch 批次
     * @return 来源包路径
     */
    public Long packageResourceIdOf(AiSkillImportBatch batch) {
        Long resourceId = batch.getPackageResourceId();
        if (resourceId == null || resourceId <= 0) {
            throw new BusinessException(ErrorCode.FILE_NOT_FOUND);
        }
        return resourceId;
    }

    /**
     * 批次来源元数据，供提交写入正式技能记录。
     *
     * @param batch 批次
     * @return 来源元数据
     */
    public SkillSourcePayload payloadOf(AiSkillImportBatch batch) {
        return new SkillSourcePayload(batch.getSourceType(), batch.getSourceUrl(), batch.getSourceRef(),
                batch.getScanRoot());
    }

    private SkillSourcePayload sourceOf(SkillSourceCommand command) {
        if (command.file() != null) {
            return new SkillSourcePayload(SkillSourceType.UPLOAD, "", "", "");
        }
        SkillSourceLocation location = locator.locate(command.url(), command.ref(), command.path());
        return new SkillSourcePayload(location.sourceType(), location.sourceUrl(), location.ref(),
                location.scanRoot());
    }

    private SkillAnchorIndex scan(Long packageResourceId, SkillSourceDownload download, SkillSourcePayload source) {
        requireAnchorNamed(packageResourceId, download.fileName());
        long limit = stagingQuota.maxBatchBytes();
        if (download.bytes() > limit) {
            throw new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED);
        }
        return anchorScanner.scan(packageResourceId, source.scanRoot());
    }

    /**
     * 单文件来源必须命名为技能说明文件：不再保留「任意单文件即技能」的兜底。
     */
    private void requireAnchorNamed(Long packageResourceId, String fileName) {
        try (InputStream input = resourceStore.openRead(packageResourceId);
             java.io.PushbackInputStream source = new java.io.PushbackInputStream(input, 4)) {
            if (!SkillArchive.isZip(source) && !SkillArchive.ENTRY_FILE.equalsIgnoreCase(fileName)) {
                throw new BusinessException(ErrorCode.SKILL_PACKAGE_INVALID, "name: " + fileName);
            }
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SKILL_PACKAGE_INVALID, e, "package");
        }
    }

    private void writeCandidates(AiSkillImportBatch batch, SkillAnchorIndex index, Long operatorId) {
        for (SkillAnchor anchor : index.anchors()) {
            AiSkillImportCandidate candidate = new AiSkillImportCandidate();
            candidate.setBatchId(batch.getBatchId());
            candidate.setRootPath(anchor.rootPath());
            candidate.setSourcePath(anchor.sourcePath());
            candidate.setSkillName(anchor.name());
            candidate.setFileCount(anchor.fileCount());
            candidate.setStatus(anchor.status());
            candidate.setMessage(anchor.message());
            candidateMapper.insert(candidate);
        }
    }

    private void markSelectable(AiSkillImportBatch batch, SkillSourcePayload source, SkillAnchorIndex index,
                                long bytes, Long operatorId) {
        AiSkillImportBatch patch = new AiSkillImportBatch();
        patch.setBatchId(batch.getBatchId());
        patch.setSourceUrl(source.sourceUrl());
        patch.setSourceRef(source.sourceRef());
        patch.setScanRoot(source.scanRoot());
        patch.setArchiveBytes(bytes);
        patch.setCandidateTotal(index.anchors().size());
        patch.setWarnings(warningCodec.encode(index.warnings()));
        patch.setPackageResourceId(batch.getPackageResourceId());
        if (batchMapper.markSelectable(patch, LocalDateTime.now(), operatorId) == 0) {
            throw new BusinessException(ErrorCode.SKILL_BATCH_STATE_INVALID);
        }
    }

    private SkillBatchVO buildVO(AiSkillImportBatch batch, int candidatePage, Integer candidateSize) {
        int total = batch.getCandidateTotal() == null ? 0 : batch.getCandidateTotal();
        int size = pageSize(candidateSize);
        int page = pageNumber(candidatePage, total, size);
        List<AiSkillImportCandidate> rows = total == 0
                ? List.of()
                : candidateMapper.selectPageByBatchId(batch.getBatchId(), page, size);
        int hidden = Math.max(0, total - (page - 1) * size - rows.size());
        List<SkillBatchCandidateVO> candidates = rows.stream().map(SkillStagingService::candidateOf).toList();
        return new SkillBatchVO(batch.getBatchId(), batch.getStatus().code(), batch.getSourceType().code(),
                batch.getSourceFileName(), batch.getSourceUrl(), batch.getSourceRef(), batch.getScanRoot(),
                iso(batch.getExpiresAt()), candidates, total, page, hidden,
                warningCodec.decode(batch.getWarnings()));
    }

    private SkillBatchSummaryVO summaryOf(AiSkillImportBatch batch) {
        return new SkillBatchSummaryVO(batch.getBatchId(), batch.getStatus().code(), batch.getSourceType().code(),
                batch.getSourceFileName(), batch.getSourceUrl(), batch.getSourceRef(), batch.getScanRoot(),
                batch.getCandidateTotal(), iso(batch.getExpiresAt()), iso(batch.getUpdateTime()));
    }

    private int pageSize(Integer candidateSize) {
        if (candidateSize == null || candidateSize <= 0) {
            return importProperties.maxCandidates();
        }
        return Math.min(candidateSize, REQUESTED_SIZE_LIMIT);
    }

    private AiSkillImportBatch newBatch(String batchId, SkillBatchPurpose purpose, SkillSourcePayload source,
                                        Long operatorId, String activeSlot) {
        AiSkillImportBatch batch = new AiSkillImportBatch();
        batch.setBatchId(batchId);
        batch.setPurpose(purpose);
        batch.setStatus(SkillBatchStatus.PREPARING);
        batch.setSourceType(source.sourceType());
        batch.setSourceUrl(source.sourceUrl());
        batch.setSourceRef(source.sourceRef());
        batch.setScanRoot(source.scanRoot());
        batch.setSourceFileName("");
        batch.setPackageResourceId(0L);
        batch.setActiveSlot(activeSlot);
        batch.setArchiveBytes(0L);
        batch.setCandidateTotal(0);
        batch.setWarnings(warningCodec.encode(List.of()));
        batch.setExpiresAt(LocalDateTime.now().plus(stagingProperties.ttl()));
        batch.setCreateUserId(operatorId);
        batch.setUpdateUserId(operatorId);
        batch.setDeleted(0);
        return batch;
    }

    private void insert(AiSkillImportBatch batch) {
        try {
            batchMapper.insert(batch);
        } catch (DuplicateKeyException e) {
            // 唯一约束 uk_batch_active_slot 原子裁决：同一管理员已有未完成批次时不创建暂存目录
            throw new BusinessException(ErrorCode.SKILL_BATCH_ALREADY_ACTIVE, e);
        }
    }

    private void failQuietly(AiSkillImportBatch batch, RuntimeException cause) {
        // 扫描耗时超过有效期时按过期处理，其余按失败处理；索引行保留到保留期结束
        boolean expired = cause instanceof BusinessException business
                && business.getErrorCode() == ErrorCode.SKILL_BATCH_EXPIRED;
        if (fail(batch, expired ? SkillBatchStatus.EXPIRED : SkillBatchStatus.FAILED)) {
            try {
                requestPackageCleanup(batch);
            } catch (RuntimeException e) {
                log.warn("Failed to register failed skill package cleanup batchId={}", batch.getBatchId(), e);
            }
        }
    }

    private void requestPackageCleanup(AiSkillImportBatch batch) {
        Long resourceId = batch.getPackageResourceId();
        if (resourceId == null || resourceId <= 0) {
            return;
        }
        resourceStore.delete(resourceId, CleanupReason.SKILL_PACKAGE);
    }

    private void persistPackageId(AiSkillImportBatch batch, Long resourceId) {
        batch.setPackageResourceId(resourceId);
        AiSkillImportBatch patch = new AiSkillImportBatch();
        patch.setBatchId(batch.getBatchId());
        patch.setPackageResourceId(resourceId);
        if (batchMapper.updateById(patch) == 0) {
            throw new BusinessException(ErrorCode.SKILL_BATCH_STATE_INVALID);
        }
    }

    private ResourceDraft beginPackageDraft() {
        return resourceStore.begin(storageProperties.stagingLocation(),
                new ResourceMetadata("application/octet-stream", null));
    }

    private SkillSourceDownload fetchAndCommit(ResourceDraft draft,
                                               Function<OutputStream, SkillSourceDownload> fetch) {
        try {
            SkillSourceDownload download = fetch.apply(draft.content());
            draft.content().close();
            resourceStore.commit(draft);
            return download;
        } catch (IOException e) {
            resourceStore.abort(draft);
            throw new BusinessException(ErrorCode.SKILL_STAGING_ERROR, e, "archive");
        } catch (RuntimeException e) {
            resourceStore.abort(draft);
            throw e;
        }
    }

    /**
     * 半批次回收入口：把失败或过期的批次落终态并释放槽位；暂存内容由清理任务按终态回收。
     *
     * @param batch  批次
     * @param target 目标状态（{@code FAILED} / {@code EXPIRED}）
     */
    private boolean fail(AiSkillImportBatch batch, SkillBatchStatus target) {
        try {
            return batchMapper.markState(batch.getBatchId(), target, releasedSlot(batch.getBatchId()),
                    Set.of(SkillBatchStatus.PREPARING, SkillBatchStatus.SELECTABLE, SkillBatchStatus.PARTIAL),
                    LocalDateTime.now(), batch.getUpdateUserId()) > 0;
        } catch (RuntimeException e) {
            log.warn("Failed to mark skill batch failed batchId={}", batch.getBatchId(), e);
            return false;
        }
    }

    /**
     * 暂存来源：重新同步管线使用。
     *
     * @param batchId           一次性批次标识
     * @param packageResourceId 来源包资源 ID
     * @param source            来源元数据
     * @param fileName          下载文件名，供单文件来源命名校验
     */
    public record StagedSource(String batchId, Long packageResourceId, SkillSourcePayload source, String fileName) {
    }
}

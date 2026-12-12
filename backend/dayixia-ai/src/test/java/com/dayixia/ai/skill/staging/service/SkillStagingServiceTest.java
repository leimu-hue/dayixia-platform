package com.dayixia.ai.skill.staging.service;

import com.dayixia.ai.skill.api.enums.SkillBatchPurpose;
import com.dayixia.ai.skill.api.enums.SkillBatchStatus;
import com.dayixia.ai.skill.api.enums.SkillCandidateStatus;
import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.api.model.SkillBatchVO;
import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.ai.skill.config.SkillStagingProperties;
import com.dayixia.ai.skill.domain.SkillSourceCommand;
import com.dayixia.ai.skill.domain.SkillSourceDownload;
import com.dayixia.ai.skill.domain.SkillSourceLocation;
import com.dayixia.ai.skill.domain.SkillSourcePayload;
import com.dayixia.ai.skill.importer.SkillAnchorScanner;
import com.dayixia.ai.skill.importer.SkillSourceLocator;
import com.dayixia.ai.skill.importer.model.SkillAnchor;
import com.dayixia.ai.skill.importer.model.SkillAnchorIndex;
import com.dayixia.ai.skill.importer.source.SkillSourceStrategy;
import com.dayixia.ai.skill.importer.source.SkillSourceStrategyRegistry;
import com.dayixia.ai.skill.staging.entity.AiSkillImportBatch;
import com.dayixia.ai.skill.staging.entity.AiSkillImportCandidate;
import com.dayixia.ai.skill.staging.mapper.AiSkillImportBatchMapper;
import com.dayixia.ai.skill.staging.mapper.AiSkillImportCandidateMapper;
import com.dayixia.ai.skill.staging.storage.LocalStagingStorage;
import com.dayixia.ai.skill.support.SkillWarningCodec;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.fileresource.api.model.ResourceMetadata;
import com.dayixia.fileresource.api.model.ResourceRef;
import com.dayixia.fileresource.api.ResourceStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 暂存批次生命周期测试（对应测试计划 2.6、2.7）：单活跃批次裁决、过期与状态前置校验、半批次回收。
 *
 * <p>用内存桩替代持久层：条件更新按「状态是否满足前置条件」模拟影响行数，
 * 关注的是服务层的状态口径与错误码映射。
 */
@ExtendWith(MockitoExtension.class)
class SkillStagingServiceTest {

    private static final long OPERATOR = 7L;
    private static final String BATCH_ID = "0123456789abcdef0123456789abcdef";

    @Mock
    private AiSkillImportBatchMapper batchMapper;
    @Mock
    private AiSkillImportCandidateMapper candidateMapper;
    @Mock
    private SkillSourceStrategyRegistry strategyRegistry;
    @Mock
    private SkillSourceLocator locator;
    @Mock
    private SkillAnchorScanner anchorScanner;
    @Mock
    private LocalStagingStorage storage;
    @Mock
    private SkillSourceStrategy strategy;
    @Mock
    private SkillWarningCodec warningCodec;
    @Mock
    private ResourceStore resourceStore;

    @TempDir
    private Path tempDir;

    private SkillStagingService stagingService;

    private static AiSkillImportBatch batch(SkillBatchStatus status, LocalDateTime expiresAt) {
        AiSkillImportBatch batch = new AiSkillImportBatch();
        batch.setBatchId(BATCH_ID);
        batch.setPurpose(SkillBatchPurpose.IMPORT);
        batch.setStatus(status);
        batch.setSourceType(SkillSourceType.UPLOAD);
        batch.setSourceUrl("");
        batch.setSourceRef("");
        batch.setScanRoot("");
        batch.setSourceFileName("skills.zip");
        batch.setActiveSlot(SkillStagingService.ownerSlot(OPERATOR));
        batch.setArchiveBytes(0L);
        batch.setCandidateTotal(1);
        batch.setWarnings("[]");
        batch.setExpiresAt(expiresAt);
        batch.setCreateUserId(OPERATOR);
        batch.setUpdateUserId(OPERATOR);
        batch.setDeleted(0);
        return batch;
    }

    private static SkillSourceCommand uploadCommand() {
        return new SkillSourceCommand(new MockMultipartFile("file", "skills.zip", "application/zip",
                "PK".getBytes(UTF_8)), null, null, null);
    }

    private static void assertErrorCode(Throwable thrown, ErrorCode expected) {
        assertThat(thrown).isInstanceOf(BusinessException.class);
        assertThat(((BusinessException) thrown).getErrorCode()).isEqualTo(expected);
    }

    @BeforeEach
    void setUp() {
        stagingService = new SkillStagingService(batchMapper, candidateMapper, strategyRegistry, locator,
                anchorScanner, storage, new SkillImportProperties(null, null, null, null, null, null, null, null,
                        null, null, null, null, null, null, null, null, null),
                new SkillStagingProperties(null, null, null, null, null, null), warningCodec, resourceStore);
        lenient().when(warningCodec.encode(any())).thenReturn("[]");
        lenient().when(warningCodec.decode(any())).thenReturn(List.of());
        lenient().when(resourceStore.save(any(), any())).thenReturn(new ResourceRef("a".repeat(32)));
        lenient().when(batchMapper.updateById(any(AiSkillImportBatch.class))).thenReturn(1);
    }

    private Path zipArchive() throws IOException {
        Path archive = tempDir.resolve("source.bin");
        try (OutputStream output = Files.newOutputStream(archive);
             ZipOutputStream zip = new ZipOutputStream(output)) {
            zip.putNextEntry(new ZipEntry("a/SKILL.md"));
            zip.write("---\nname: a\ndescription: d\n---\n\n# 指令\n".getBytes(UTF_8));
            zip.closeEntry();
        }
        return archive;
    }

    private void stubResourceRead(Path archive) throws IOException {
        when(resourceStore.openRead(new ResourceRef("a".repeat(32))))
                .thenAnswer(invocation -> Files.newInputStream(archive));
    }

    @Test
    void prepare_duplicateActiveSlotMapsToAlreadyActive() {
        when(batchMapper.insert(any(AiSkillImportBatch.class))).thenThrow(new org.springframework.dao.DuplicateKeyException("slot"));

        assertThatThrownBy(() -> stagingService.prepare(uploadCommand(), OPERATOR))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.SKILL_BATCH_ALREADY_ACTIVE));
        verify(storage, never()).createBatchArchive(anyString());
        verify(storage).releaseBatchReservation(anyString());
    }

    @Test
    void prepare_requiresOperatorId() {
        assertThatThrownBy(() -> stagingService.prepare(uploadCommand(), 0L))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.PARAM_INVALID));
        verify(batchMapper, never()).insert(any(AiSkillImportBatch.class));
    }

    @Test
    void prepare_totalCapacityReachedIsRejected() {
        doThrow(new BusinessException(ErrorCode.FILE_SIZE_EXCEEDED))
                .when(storage).reserveBatch(anyString(), anyLong());

        assertThatThrownBy(() -> stagingService.prepare(uploadCommand(), OPERATOR))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.FILE_SIZE_EXCEEDED));
        verify(batchMapper, never()).insert(any(AiSkillImportBatch.class));
    }

    @Test
    void prepare_singleFileNotNamedSkillMdIsRejectedAndBatchFailed() throws IOException {
        Path archive = tempDir.resolve("source.bin");
        Files.writeString(archive, "# 指令\n", UTF_8);
        AtomicReference<AiSkillImportBatch> inserted = new AtomicReference<>();
        when(batchMapper.insert(any(AiSkillImportBatch.class))).thenAnswer(invocation -> {
            inserted.set(invocation.getArgument(0));
            return 1;
        });
        when(storage.createBatchArchive(anyString())).thenReturn(archive);
        stubResourceRead(archive);
        when(strategyRegistry.get(SkillSourceType.UPLOAD)).thenReturn(strategy);
        when(strategy.fetch(any(), eq(archive))).thenReturn(new SkillSourceDownload(
                new SkillSourcePayload(SkillSourceType.UPLOAD, "", "", ""), "notes.md", 10L));

        assertThatThrownBy(() -> stagingService.prepare(uploadCommand(), OPERATOR))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.SKILL_PACKAGE_INVALID));
        verify(batchMapper).markState(eq(inserted.get().getBatchId()), eq(SkillBatchStatus.FAILED),
                eq(SkillStagingService.releasedSlot(inserted.get().getBatchId())), any(), any(), eq(OPERATOR));
        // 临时取源文件在准备结束时删除；扫描不应在文件名校验前启动
        verify(storage).deleteBatch(inserted.get().getBatchId());
        verify(anchorScanner, never()).scan(any(ResourceRef.class), anyString());
    }

    @Test
    void prepare_writesCandidatesAndReturnsSelectableBatch() throws IOException {
        Path archive = zipArchive();
        AtomicReference<AiSkillImportBatch> inserted = new AtomicReference<>();
        when(batchMapper.insert(any(AiSkillImportBatch.class))).thenAnswer(invocation -> {
            inserted.set(invocation.getArgument(0));
            return 1;
        });
        when(storage.createBatchArchive(anyString())).thenReturn(archive);
        stubResourceRead(archive);
        when(strategyRegistry.get(SkillSourceType.UPLOAD)).thenReturn(strategy);
        when(strategy.fetch(any(), eq(archive))).thenReturn(new SkillSourceDownload(
                new SkillSourcePayload(SkillSourceType.UPLOAD, "", "", ""), "skills.zip", 128L));
        when(anchorScanner.scan(new ResourceRef("a".repeat(32)), ""))
                .thenReturn(new SkillAnchorIndex(false, "", List.of(
                new SkillAnchor("a", "a", "a", 1, SkillCandidateStatus.READY, "", List.of())), List.of()));
        // 模拟条件更新：置 SELECTABLE 并把扫描结果写回批次
        when(batchMapper.markSelectable(any(), any(), eq(OPERATOR))).thenAnswer(invocation -> {
            AiSkillImportBatch patch = invocation.getArgument(0);
            AiSkillImportBatch current = inserted.get();
            current.setStatus(SkillBatchStatus.SELECTABLE);
            current.setCandidateTotal(patch.getCandidateTotal());
            current.setArchiveBytes(patch.getArchiveBytes());
            return 1;
        });
        when(batchMapper.selectOwned(anyString(), eq(OPERATOR))).thenAnswer(invocation -> inserted.get());
        AiSkillImportCandidate candidate = new AiSkillImportCandidate();
        candidate.setId(1L);
        candidate.setBatchId(BATCH_ID);
        candidate.setRootPath("a");
        candidate.setSkillName("a");
        candidate.setFileCount(1);
        candidate.setStatus(SkillCandidateStatus.READY);
        when(candidateMapper.insert(any(AiSkillImportCandidate.class))).thenAnswer(invocation -> {
            ((AiSkillImportCandidate) invocation.getArgument(0)).setId(1L);
            return 1;
        });
        when(candidateMapper.selectPageByBatchId(anyString(), eq(1), eq(5))).thenReturn(List.of(candidate));

        SkillBatchVO vo = stagingService.prepare(uploadCommand(), OPERATOR);

        assertThat(vo.status()).isEqualTo("SELECTABLE");
        assertThat(vo.candidateTotal()).isEqualTo(1);
        assertThat(vo.candidates()).extracting(candidateVO -> candidateVO.candidateId()).containsExactly("1");
        assertThat(vo.candidates()).extracting(candidateVO -> candidateVO.path()).containsExactly("a");
        assertThat(vo.sourceFileName()).isEqualTo("skills.zip");
        verify(candidateMapper).insert(any(AiSkillImportCandidate.class));
        verify(storage).deleteBatch(inserted.get().getBatchId());
    }

    @Test
    void get_missingBatchIsNotFound() {
        when(batchMapper.selectOwned(BATCH_ID, OPERATOR)).thenReturn(null);

        assertThatThrownBy(() -> stagingService.get(BATCH_ID, 1, null, OPERATOR))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.SKILL_BATCH_NOT_FOUND));
    }

    @Test
    void get_expiredBatchIsRejected() {
        when(batchMapper.selectOwned(BATCH_ID, OPERATOR))
                .thenReturn(batch(SkillBatchStatus.EXPIRED, LocalDateTime.now().plusHours(1)));

        assertThatThrownBy(() -> stagingService.get(BATCH_ID, 1, null, OPERATOR))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.SKILL_BATCH_EXPIRED));
    }

    @Test
    void get_activeBatchPastExpiryIsRejected() {
        when(batchMapper.selectOwned(BATCH_ID, OPERATOR))
                .thenReturn(batch(SkillBatchStatus.SELECTABLE, LocalDateTime.now().minusMinutes(1)));

        assertThatThrownBy(() -> stagingService.get(BATCH_ID, 1, null, OPERATOR))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.SKILL_BATCH_EXPIRED));
    }

    @Test
    void get_lastPageIsClampedWhenRequestedPageExceedsTotal() {
        when(batchMapper.selectOwned(BATCH_ID, OPERATOR))
                .thenReturn(batch(SkillBatchStatus.SELECTABLE, LocalDateTime.now().plusHours(1)));
        AiSkillImportCandidate candidate = new AiSkillImportCandidate();
        candidate.setBatchId(BATCH_ID);
        candidate.setRootPath("a");
        candidate.setSkillName("a");
        candidate.setFileCount(0);
        candidate.setStatus(SkillCandidateStatus.READY);
        when(candidateMapper.selectPageByBatchId(BATCH_ID, 1, 5)).thenReturn(List.of(candidate));

        SkillBatchVO vo = stagingService.get(BATCH_ID, 9, null, OPERATOR);

        // 候选总数 1、单页 5：越界页码回落到第 1 页且无隐藏项
        assertThat(vo.candidatePage()).isEqualTo(1);
        assertThat(vo.hiddenCount()).isZero();
    }

    @Test
    void abandon_terminalBatchIsStateInvalid() {
        when(batchMapper.selectOwned(BATCH_ID, OPERATOR))
                .thenReturn(batch(SkillBatchStatus.COMMITTED, LocalDateTime.now().plusHours(1)));

        assertThatThrownBy(() -> stagingService.abandon(BATCH_ID, OPERATOR))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.SKILL_BATCH_STATE_INVALID));
        verify(batchMapper, never()).markState(anyString(), any(), anyString(), any(), any(), anyLong());
    }

    @Test
    void abandon_conditionalUpdateMissIsStateInvalid() {
        when(batchMapper.selectOwned(BATCH_ID, OPERATOR))
                .thenReturn(batch(SkillBatchStatus.SELECTABLE, LocalDateTime.now().plusHours(1)));
        when(batchMapper.markState(eq(BATCH_ID), eq(SkillBatchStatus.ABANDONED), anyString(), any(), any(),
                eq(OPERATOR))).thenReturn(0);

        assertThatThrownBy(() -> stagingService.abandon(BATCH_ID, OPERATOR))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.SKILL_BATCH_STATE_INVALID));
        verify(storage, never()).deleteBatch(anyString());
    }

    @Test
    void abandon_onlyMarksStateAndLeavesArchiveToCleaner() {
        when(batchMapper.selectOwned(BATCH_ID, OPERATOR))
                .thenReturn(batch(SkillBatchStatus.SELECTABLE, LocalDateTime.now().plusHours(1)));
        when(batchMapper.markState(eq(BATCH_ID), eq(SkillBatchStatus.ABANDONED),
                eq(SkillStagingService.releasedSlot(BATCH_ID)), any(), any(), eq(OPERATOR))).thenReturn(1);

        stagingService.abandon(BATCH_ID, OPERATOR);

        // 接口不碰文件系统：删目录是纯 I/O，大包会拉长响应；暂存内容由清理任务按终态回收
        verify(storage, never()).deleteBatch(anyString());
    }

    @Test
    void abandon_preparingBatchIsAccepted() {
        when(batchMapper.selectOwned(BATCH_ID, OPERATOR))
                .thenReturn(batch(SkillBatchStatus.PREPARING, LocalDateTime.now().plusHours(1)));
        when(batchMapper.markState(eq(BATCH_ID), eq(SkillBatchStatus.ABANDONED),
                eq(SkillStagingService.releasedSlot(BATCH_ID)), any(), any(), eq(OPERATOR))).thenReturn(1);

        stagingService.abandon(BATCH_ID, OPERATOR);

        // 准备中也能放弃：它占着槽位却没有候选，不给放弃就只能等超时回收；目录同样交给清理任务
        verify(storage, never()).deleteBatch(anyString());
    }

    @Test
    void requireCommittable_preparingBatchIsStateInvalid() {
        when(batchMapper.selectOwned(BATCH_ID, OPERATOR))
                .thenReturn(batch(SkillBatchStatus.PREPARING, LocalDateTime.now().plusHours(1)));

        assertThatThrownBy(() -> stagingService.requireCommittable(BATCH_ID, OPERATOR))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.SKILL_BATCH_STATE_INVALID));
    }

    @Test
    void requireCommittable_partialBatchIsAccepted() {
        AiSkillImportBatch partial = batch(SkillBatchStatus.PARTIAL, LocalDateTime.now().plusHours(1));
        when(batchMapper.selectOwned(BATCH_ID, OPERATOR)).thenReturn(partial);

        assertThat(stagingService.requireCommittable(BATCH_ID, OPERATOR)).isSameAs(partial);
    }

    @Test
    void markCommitResult_keepsSlotWhenSomeItemsFailed() {
        AiSkillImportBatch partial = batch(SkillBatchStatus.SELECTABLE, LocalDateTime.now().plusHours(1));
        when(batchMapper.markState(eq(BATCH_ID), eq(SkillBatchStatus.PARTIAL),
                eq(SkillStagingService.ownerSlot(OPERATOR)), any(), any(), eq(OPERATOR))).thenReturn(1);

        stagingService.markCommitResult(partial, false, OPERATOR);

        verify(batchMapper).markState(eq(BATCH_ID), eq(SkillBatchStatus.PARTIAL),
                eq(SkillStagingService.ownerSlot(OPERATOR)), any(), any(), eq(OPERATOR));
    }

    @Test
    void listResumable_filtersExpiredBatches() {
        when(batchMapper.selectResumable(SkillStagingService.ownerSlot(OPERATOR)))
                .thenReturn(List.of(batch(SkillBatchStatus.SELECTABLE, LocalDateTime.now().plusHours(1)),
                        batch(SkillBatchStatus.SELECTABLE, LocalDateTime.now().minusMinutes(1))));

        assertThat(stagingService.listResumable(OPERATOR)).hasSize(1);
    }

    @Test
    void stageResync_usesResyncSlotAndDoesNotClaimActiveSlot() throws IOException {
        Path archive = zipArchive();
        when(batchMapper.insert(any(AiSkillImportBatch.class))).thenReturn(1);
        when(storage.createBatchArchive(anyString())).thenReturn(archive);
        stubResourceRead(archive);
        when(strategyRegistry.get(SkillSourceType.GITHUB)).thenReturn(strategy);
        when(strategy.resync(any(), eq(archive))).thenReturn(new SkillSourceDownload(
                new SkillSourcePayload(SkillSourceType.GITHUB, "https://github.com/a/b", "main", ""),
                "b.zip", 64L));

        var staged = stagingService.stageResync(resyncTarget(), OPERATOR);

        assertThat(staged.packageRef()).isEqualTo(new ResourceRef("a".repeat(32)));
        assertThat(staged.fileName()).isEqualTo("b.zip");
        verify(storage).deleteBatch(staged.batchId());
        var captor = org.mockito.ArgumentCaptor.forClass(AiSkillImportBatch.class);
        verify(batchMapper).insert(captor.capture());
        assertThat(captor.getValue().getActiveSlot())
                .isEqualTo(SkillStagingService.SLOT_RESYNC_PREFIX + captor.getValue().getBatchId());
        assertThat(captor.getValue().getPurpose()).isEqualTo(SkillBatchPurpose.RESYNC);
    }

    private static com.dayixia.ai.skill.entity.AiSkill resyncTarget() {
        com.dayixia.ai.skill.entity.AiSkill skill = new com.dayixia.ai.skill.entity.AiSkill();
        skill.setId(1L);
        skill.setName("a");
        skill.setSourceType(SkillSourceType.GITHUB);
        skill.setSourceUrl("https://github.com/a/b");
        skill.setSourceRef("main");
        skill.setSourcePath("a");
        return skill;
    }

    @Test
    void payloadOf_carriesBatchSourceCoordinates() {
        AiSkillImportBatch batch = batch(SkillBatchStatus.SELECTABLE, LocalDateTime.now().plusHours(1));
        batch.setSourceType(SkillSourceType.GITHUB);
        batch.setSourceUrl("https://github.com/a/b");
        batch.setSourceRef("main");
        batch.setScanRoot("skills");

        SkillSourcePayload payload = stagingService.payloadOf(batch);

        assertThat(payload.sourceType()).isEqualTo(SkillSourceType.GITHUB);
        assertThat(payload.sourceUrl()).isEqualTo("https://github.com/a/b");
        assertThat(payload.sourceRef()).isEqualTo("main");
        assertThat(payload.scanRoot()).isEqualTo("skills");
    }
}

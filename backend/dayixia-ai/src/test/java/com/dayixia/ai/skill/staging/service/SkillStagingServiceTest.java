package com.dayixia.ai.skill.staging.service;

import com.dayixia.ai.skill.api.enums.SkillBatchPurpose;
import com.dayixia.ai.skill.api.enums.SkillBatchStatus;
import com.dayixia.ai.skill.api.enums.SkillCandidateStatus;
import com.dayixia.ai.skill.api.enums.SkillSourceType;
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
import com.dayixia.ai.skill.importer.SkillSourceLocator;
import com.dayixia.ai.skill.importer.model.SkillAnchor;
import com.dayixia.ai.skill.importer.model.SkillAnchorIndex;
import com.dayixia.ai.skill.importer.source.SkillSourceStrategy;
import com.dayixia.ai.skill.importer.source.SkillSourceStrategyRegistry;
import com.dayixia.ai.skill.staging.converter.SkillStagingConverterImpl;
import com.dayixia.ai.skill.staging.entity.AiSkillImportBatch;
import com.dayixia.ai.skill.staging.entity.AiSkillImportCandidate;
import com.dayixia.ai.skill.staging.mapper.AiSkillImportBatchMapper;
import com.dayixia.ai.skill.staging.mapper.AiSkillImportCandidateMapper;
import com.dayixia.ai.skill.support.SkillWarningCodec;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.dayixia.common.tx.TransactionHelper;
import com.dayixia.fileresource.api.ResourceStore;
import com.dayixia.fileresource.api.enums.CleanupReason;
import com.dayixia.fileresource.api.model.ResourceDraft;
import com.dayixia.fileresource.api.model.ResourceLocation;
import com.dayixia.fileresource.api.model.ResourceMetadata;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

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
    private SkillStagingQuota stagingQuota;
    @Mock
    private SkillSourceStrategy strategy;
    @Mock
    private SkillWarningCodec warningCodec;
    @Mock
    private ResourceStore resourceStore;
    @Mock
    private TransactionHelper transactionHelper;

    private SkillStagingService stagingService;
    private ByteArrayOutputStream draftContent;
    private ResourceDraft draft;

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

    private static AiSkill resyncTarget() {
        AiSkill skill = new AiSkill();
        skill.setId(1L);
        skill.setName("a");
        skill.setSourceType(SkillSourceType.GITHUB);
        skill.setSourceUrl("https://github.com/a/b");
        skill.setSourceRef("main");
        skill.setSourcePath("a");
        return skill;
    }

    @BeforeEach
    void setUp() {
        stagingService = new SkillStagingService(batchMapper, candidateMapper, new SkillStagingConverterImpl(),
                strategyRegistry, locator, anchorScanner, stagingQuota, new SkillStorageProperties("skill"),
                new SkillImportProperties(null, null, null, null, null, null, null, null,
                        null, null, null, null, null, null, null, null, null),
                new SkillStagingProperties(null, null, null, null, null), warningCodec, resourceStore,
                transactionHelper);
        lenient().doAnswer(invocation -> {
            ((Runnable) invocation.getArgument(0)).run();
            return null;
        }).when(transactionHelper).executeInTransactionWithoutResult(any(Runnable.class));
        lenient().when(warningCodec.encode(any())).thenReturn("[]");
        lenient().when(warningCodec.decode(any())).thenReturn(List.of());
        lenient().when(stagingQuota.maxBatchBytes()).thenReturn(200L * 1024 * 1024);
        draftContent = new ByteArrayOutputStream();
        draft = mock(ResourceDraft.class);
        lenient().when(resourceStore.begin(any(ResourceLocation.class), any(ResourceMetadata.class))).thenReturn(draft);
        lenient().when(draft.resourceId()).thenReturn(17L);
        lenient().when(draft.content()).thenReturn(draftContent);
        lenient().when(resourceStore.commit(draft)).thenReturn(17L);
        lenient().when(resourceStore.openRead(17L))
                .thenAnswer(invocation -> new ByteArrayInputStream(draftContent.toByteArray()));
        lenient().when(batchMapper.updateById(any(AiSkillImportBatch.class))).thenReturn(1);
    }

    private byte[] zipArchive() throws IOException {
        ByteArrayOutputStream archive = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(archive)) {
            zip.putNextEntry(new ZipEntry("a/SKILL.md"));
            zip.write("---\nname: a\ndescription: d\n---\n\n# 指令\n".getBytes(UTF_8));
            zip.closeEntry();
        }
        return archive.toByteArray();
    }

    private void writeSource(OutputStream output, byte[] bytes) throws IOException {
        output.write(bytes);
    }

    @Test
    void prepare_duplicateActiveSlotMapsToAlreadyActive() {
        when(batchMapper.insert(any(AiSkillImportBatch.class))).thenThrow(new DuplicateKeyException("slot"));

        assertThatThrownBy(() -> stagingService.prepare(uploadCommand(), OPERATOR))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.SKILL_BATCH_ALREADY_ACTIVE));
        verify(stagingQuota).release(anyString());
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
                .when(stagingQuota).reserve(anyString(), anyLong());

        assertThatThrownBy(() -> stagingService.prepare(uploadCommand(), OPERATOR))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.FILE_SIZE_EXCEEDED));
        verify(batchMapper, never()).insert(any(AiSkillImportBatch.class));
    }

    @Test
    void prepare_singleFileNotNamedSkillMdIsRejectedAndBatchFailed() throws IOException {
        byte[] archive = "# 指令\n".getBytes(UTF_8);
        AtomicReference<AiSkillImportBatch> inserted = new AtomicReference<>();
        when(batchMapper.insert(any(AiSkillImportBatch.class))).thenAnswer(invocation -> {
            inserted.set(invocation.getArgument(0));
            return 1;
        });
        when(strategyRegistry.get(SkillSourceType.UPLOAD)).thenReturn(strategy);
        when(strategy.fetch(any(), any(OutputStream.class))).thenAnswer(invocation -> {
            writeSource(invocation.getArgument(1), archive);
            return new SkillSourceDownload(
                    new SkillSourcePayload(SkillSourceType.UPLOAD, "", "", ""), "notes.md", 10L);
        });
        when(batchMapper.markState(anyString(), eq(SkillBatchStatus.FAILED), anyString(), any(), any(),
                eq(OPERATOR))).thenReturn(1);

        assertThatThrownBy(() -> stagingService.prepare(uploadCommand(), OPERATOR))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.SKILL_PACKAGE_INVALID));
        verify(batchMapper).markState(eq(inserted.get().getBatchId()), eq(SkillBatchStatus.FAILED),
                eq(SkillStagingService.releasedSlot(inserted.get().getBatchId())), any(), any(), eq(OPERATOR));
        verify(resourceStore).delete(17L, CleanupReason.SKILL_PACKAGE);
        verify(anchorScanner, never()).scan(any(Long.class), anyString());
    }

    @Test
    void prepare_writesCandidatesAndReturnsSelectableBatch() throws IOException {
        byte[] archive = zipArchive();
        AtomicReference<AiSkillImportBatch> inserted = new AtomicReference<>();
        when(batchMapper.insert(any(AiSkillImportBatch.class))).thenAnswer(invocation -> {
            inserted.set(invocation.getArgument(0));
            return 1;
        });
        when(strategyRegistry.get(SkillSourceType.UPLOAD)).thenReturn(strategy);
        when(strategy.fetch(any(), any(OutputStream.class))).thenAnswer(invocation -> {
            writeSource(invocation.getArgument(1), archive);
            return new SkillSourceDownload(
                    new SkillSourcePayload(SkillSourceType.UPLOAD, "", "", ""), "skills.zip", 128L);
        });
        when(anchorScanner.scan(17L, ""))
                .thenReturn(new SkillAnchorIndex(false, "", List.of(
                        new SkillAnchor("a", "a", "a", 1, SkillCandidateStatus.READY, "", List.of())), List.of()));
        // 模拟条件更新：置 SELECTABLE 并把扫描结果写回批次
        when(batchMapper.markSelectable(anyString(), any())).thenAnswer(invocation -> {
            AiSkillImportBatch patch = invocation.getArgument(1);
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
        verify(resourceStore).commit(draft);
        verify(stagingQuota).release(inserted.get().getBatchId());
    }

    @Test
    void prepare_persistsResolvedGithubRefFromDownload() throws IOException {
        byte[] archive = zipArchive();
        String url = "https://github.com/a/b";
        AtomicReference<AiSkillImportBatch> inserted = new AtomicReference<>();
        when(batchMapper.insert(any(AiSkillImportBatch.class))).thenAnswer(invocation -> {
            inserted.set(invocation.getArgument(0));
            return 1;
        });
        when(locator.locate(url, null, null))
                .thenReturn(new SkillSourceLocation(SkillSourceType.GITHUB, url, "a", "b", "", "", "b.zip"));
        when(strategyRegistry.get(SkillSourceType.GITHUB)).thenReturn(strategy);
        when(strategy.fetch(any(), any(OutputStream.class))).thenAnswer(invocation -> {
            writeSource(invocation.getArgument(1), archive);
            return new SkillSourceDownload(
                    new SkillSourcePayload(SkillSourceType.GITHUB, url, "trunk", ""), "b.zip", 128L);
        });
        when(anchorScanner.scan(17L, "")).thenReturn(new SkillAnchorIndex(false, "", List.of(
                new SkillAnchor("a", "a", "a", 1, SkillCandidateStatus.READY, "", List.of())), List.of()));
        ArgumentCaptor<AiSkillImportBatch> selectablePatch = ArgumentCaptor.forClass(AiSkillImportBatch.class);
        when(batchMapper.markSelectable(anyString(), selectablePatch.capture())).thenAnswer(invocation -> {
            AiSkillImportBatch patch = invocation.getArgument(1);
            AiSkillImportBatch current = inserted.get();
            current.setStatus(SkillBatchStatus.SELECTABLE);
            current.setSourceRef(patch.getSourceRef());
            return 1;
        });
        when(batchMapper.selectOwned(anyString(), eq(OPERATOR))).thenAnswer(invocation -> inserted.get());

        stagingService.prepare(new SkillSourceCommand(null, url, null, null), OPERATOR);

        assertThat(selectablePatch.getValue().getSourceRef()).isEqualTo("trunk");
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
    }

    @Test
    void abandon_onlyMarksStateAndLeavesArchiveToCleaner() {
        AiSkillImportBatch batch = batch(SkillBatchStatus.SELECTABLE, LocalDateTime.now().plusHours(1));
        batch.setPackageResourceId(17L);
        when(batchMapper.selectOwned(BATCH_ID, OPERATOR)).thenReturn(batch);
        when(batchMapper.markState(eq(BATCH_ID), eq(SkillBatchStatus.ABANDONED),
                eq(SkillStagingService.releasedSlot(BATCH_ID)), any(), any(), eq(OPERATOR))).thenReturn(1);

        stagingService.abandon(BATCH_ID, OPERATOR);

        verify(batchMapper).markState(eq(BATCH_ID), eq(SkillBatchStatus.ABANDONED),
                eq(SkillStagingService.releasedSlot(BATCH_ID)), any(), any(), eq(OPERATOR));
        // 接口不碰文件系统：只登记异步清理，实际删除由清理任务按终态回收
        verify(resourceStore).delete(17L, CleanupReason.SKILL_PACKAGE);
    }

    @Test
    void abandon_preparingBatchIsAccepted() {
        when(batchMapper.selectOwned(BATCH_ID, OPERATOR))
                .thenReturn(batch(SkillBatchStatus.PREPARING, LocalDateTime.now().plusHours(1)));
        when(batchMapper.markState(eq(BATCH_ID), eq(SkillBatchStatus.ABANDONED),
                eq(SkillStagingService.releasedSlot(BATCH_ID)), any(), any(), eq(OPERATOR))).thenReturn(1);

        stagingService.abandon(BATCH_ID, OPERATOR);

        // 准备中也能放弃：它占着槽位却没有候选，不给放弃就只能等超时回收；目录同样交给清理任务
        verify(batchMapper).markState(eq(BATCH_ID), eq(SkillBatchStatus.ABANDONED),
                eq(SkillStagingService.releasedSlot(BATCH_ID)), any(), any(), eq(OPERATOR));
        verifyNoInteractions(resourceStore);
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
        byte[] archive = zipArchive();
        when(batchMapper.insert(any(AiSkillImportBatch.class))).thenReturn(1);
        when(strategyRegistry.get(SkillSourceType.GITHUB)).thenReturn(strategy);
        when(strategy.resync(any(), any(OutputStream.class))).thenAnswer(invocation -> {
            writeSource(invocation.getArgument(1), archive);
            return new SkillSourceDownload(
                    new SkillSourcePayload(SkillSourceType.GITHUB, "https://github.com/a/b", "main", ""),
                    "b.zip", 64L);
        });

        var staged = stagingService.stageResync(resyncTarget(), OPERATOR);

        assertThat(staged.packageResourceId()).isEqualTo(17L);
        assertThat(staged.fileName()).isEqualTo("b.zip");
        verify(stagingQuota).release(staged.batchId());
        var captor = ArgumentCaptor.forClass(AiSkillImportBatch.class);
        verify(batchMapper).insert(captor.capture());
        assertThat(captor.getValue().getActiveSlot())
                .isEqualTo(SkillStagingService.SLOT_RESYNC_PREFIX + captor.getValue().getBatchId());
        assertThat(captor.getValue().getPurpose()).isEqualTo(SkillBatchPurpose.RESYNC);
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

    @Test
    void discardResync_marksAbandonedAndRequestsCleanup() {
        AiSkillImportBatch batch = batch(SkillBatchStatus.SELECTABLE, LocalDateTime.now().plusHours(1));
        batch.setPackageResourceId(17L);
        when(batchMapper.markState(eq(BATCH_ID), eq(SkillBatchStatus.ABANDONED),
                eq(SkillStagingService.releasedSlot(BATCH_ID)),
                eq(java.util.Set.of(SkillBatchStatus.PREPARING, SkillBatchStatus.SELECTABLE,
                        SkillBatchStatus.PARTIAL)),
                any(), eq(0L))).thenReturn(1);
        when(batchMapper.selectById(BATCH_ID)).thenReturn(batch);

        stagingService.discardResync(BATCH_ID);

        verify(transactionHelper).executeInTransactionWithoutResult(any(Runnable.class));
        verify(resourceStore).delete(17L, CleanupReason.SKILL_PACKAGE);
    }

    @Test
    void discardResync_swallowsCleanupFailure() {
        when(batchMapper.markState(eq(BATCH_ID), eq(SkillBatchStatus.ABANDONED),
                eq(SkillStagingService.releasedSlot(BATCH_ID)), any(), any(), eq(0L)))
                .thenThrow(new IllegalStateException("db down"));

        assertThatCode(() -> stagingService.discardResync(BATCH_ID)).doesNotThrowAnyException();

        verify(transactionHelper).executeInTransactionWithoutResult(any(Runnable.class));
        verifyNoInteractions(resourceStore);
    }
}

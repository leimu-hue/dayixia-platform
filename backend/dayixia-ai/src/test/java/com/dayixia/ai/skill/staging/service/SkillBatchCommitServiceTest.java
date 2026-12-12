package com.dayixia.ai.skill.staging.service;

import com.dayixia.ai.skill.api.enums.SkillBatchStatus;
import com.dayixia.ai.skill.api.enums.SkillCandidateStatus;
import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.api.model.SkillBatchCommitRequest;
import com.dayixia.ai.skill.api.model.SkillBatchCommitResultVO;
import com.dayixia.ai.skill.api.model.SkillVO;
import com.dayixia.ai.skill.config.SkillImportProperties;
import com.dayixia.ai.skill.domain.SkillFrontmatter;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 批量提交测试（对应测试计划 2.8）：勾选项归属、逐项结果与批次状态回写。
 *
 * <p>单项失败只记该项结果，整批继续；全部成功才释放活跃槽位。
 */
@ExtendWith(MockitoExtension.class)
class SkillBatchCommitServiceTest {

    private static final String BATCH_ID = "0123456789abcdef0123456789abcdef";
    private static final long OPERATOR = 7L;

    @Mock
    private SkillStagingService stagingService;
    @Mock
    private AiSkillImportCandidateMapper candidateMapper;
    @Mock
    private SkillPackageReader packageReader;
    @Mock
    private SkillPackageWriter packageWriter;

    private SkillBatchCommitService commitService;

    private static AiSkillImportCandidate candidate(long id, String rootPath, String sourcePath, String name) {
        AiSkillImportCandidate candidate = new AiSkillImportCandidate();
        candidate.setId(id);
        candidate.setBatchId(BATCH_ID);
        candidate.setRootPath(rootPath);
        candidate.setSourcePath(sourcePath);
        candidate.setSkillName(name);
        candidate.setFileCount(1);
        candidate.setStatus(SkillCandidateStatus.READY);
        return candidate;
    }

    private static AiSkillImportBatch batch() {
        AiSkillImportBatch batch = new AiSkillImportBatch();
        batch.setBatchId(BATCH_ID);
        batch.setStatus(SkillBatchStatus.SELECTABLE);
        batch.setSourceType(SkillSourceType.UPLOAD);
        batch.setPackageResourceRef("a".repeat(32));
        batch.setCreateUserId(OPERATOR);
        return batch;
    }

    private static SkillPackage pkg(String name) {
        return new SkillPackage(new SkillFrontmatter(name, "d", "", "{}"), "body", List.of(), List.of());
    }

    private static SkillVO skillVO() {
        return new SkillVO(1L, "a", "d", "", 1, 0, "UPLOAD", "", 0, 10, 1, "", "");
    }

    private static SkillBatchCommitRequest request(String... candidateIds) {
        return new SkillBatchCommitRequest(List.of(candidateIds), false);
    }

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding("UTF-8");
        Locale.setDefault(Locale.ENGLISH);
        commitService = new SkillBatchCommitService(stagingService, candidateMapper, packageReader, packageWriter,
                new SkillImportProperties(null, null, null, null, null, null, null, null, null, null, null, null,
                        null, null, null, null, null),
                messageSource);
        // 参数校验类用例在取资源引用之前就返回，故不加严格校验
        lenient().when(stagingService.packageRefOf(any())).thenReturn(new ResourceRef("a".repeat(32)));
        lenient().when(stagingService.payloadOf(any()))
                .thenReturn(new SkillSourcePayload(SkillSourceType.UPLOAD, "", "", ""));
    }

    @Test
    void commit_emptyCandidateIdsIsParamInvalid() {
        assertThatThrownBy(() -> commitService.commit(BATCH_ID, request(), OPERATOR))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.PARAM_INVALID));
        verify(stagingService, never()).requireCommittable(anyString(), any());
    }

    @Test
    void commit_nonnumericCandidateIdIsRejected() {
        assertThatThrownBy(() -> commitService.commit(BATCH_ID, request("candidate-a"), OPERATOR))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.SKILL_BATCH_PATH_INVALID));
        verify(stagingService, never()).requireCommittable(anyString(), any());
    }

    @Test
    void commit_moreThanBatchSizeLimitIsPathInvalid() {
        when(stagingService.requireCommittable(BATCH_ID, OPERATOR)).thenReturn(batch());
        String[] candidateIds = new String[21];
        for (int index = 0; index < candidateIds.length; index++) {
            candidateIds[index] = String.valueOf(index + 1);
        }

        assertThatThrownBy(() -> commitService.commit(BATCH_ID, request(candidateIds), OPERATOR))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.SKILL_BATCH_PATH_INVALID));
        verify(candidateMapper, never()).selectByBatchIdAndIds(anyString(), any());
    }

    @Test
    void commit_pathOutsideCandidateIndexIsPathInvalid() {
        when(stagingService.requireCommittable(BATCH_ID, OPERATOR)).thenReturn(batch());
        when(candidateMapper.selectByBatchIdAndIds(BATCH_ID, List.of(1L))).thenReturn(List.of());

        assertThatThrownBy(() -> commitService.commit(BATCH_ID, request("1"), OPERATOR))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.SKILL_BATCH_PATH_INVALID));
    }

    @Test
    void commit_createdItemReleasesSlotAndReportsCommitted() {
        when(stagingService.requireCommittable(BATCH_ID, OPERATOR)).thenReturn(batch());
        when(candidateMapper.selectByBatchIdAndIds(BATCH_ID, List.of(1L)))
                .thenReturn(List.of(candidate(1L, "a", "a", "a")));
        when(packageReader.read(any(ResourceRef.class), eq("a"))).thenReturn(pkg("a"));
        when(packageWriter.write(any(), any(), eq("a"), anyBoolean()))
                .thenReturn(new SkillWriteResult(skillVO(), true, true, List.of()));

        SkillBatchCommitResultVO result = commitService.commit(BATCH_ID, request("1"), OPERATOR);

        assertThat(result.batchStatus()).isEqualTo("COMMITTED");
        assertThat(result.succeeded()).isEqualTo(1);
        assertThat(result.failed()).isZero();
        assertThat(result.items().get(0).status()).isEqualTo("CREATED");
        assertThat(result.items().get(0).errorCode()).isZero();
        verify(stagingService).markCommitResult(any(), eq(true), eq(OPERATOR));
    }

    @Test
    void commit_nameConflictIsItemConflictAndKeepsBatchPartial() {
        when(stagingService.requireCommittable(BATCH_ID, OPERATOR)).thenReturn(batch());
        when(candidateMapper.selectByBatchIdAndIds(BATCH_ID, List.of(1L, 2L)))
                .thenReturn(List.of(candidate(1L, "a", "a", "a"), candidate(2L, "b", "skills/b", "b")));
        when(packageReader.read(any(ResourceRef.class), eq("a"))).thenReturn(pkg("a"));
        when(packageReader.read(any(ResourceRef.class), eq("skills/b"))).thenReturn(pkg("b"));
        when(packageWriter.write(any(), any(), eq("a"), anyBoolean())).thenThrow(
                new BusinessException(ErrorCode.SKILL_NAME_EXISTS, "a"));
        when(packageWriter.write(any(), any(), eq("skills/b"), anyBoolean()))
                .thenReturn(new SkillWriteResult(skillVO(), true, true, List.of()));

        SkillBatchCommitResultVO result = commitService.commit(BATCH_ID, request("1", "2"), OPERATOR);

        assertThat(result.batchStatus()).isEqualTo("PARTIAL");
        assertThat(result.succeeded()).isEqualTo(1);
        assertThat(result.failed()).isEqualTo(1);
        assertThat(result.items().get(0).status()).isEqualTo("CONFLICT");
        assertThat(result.items().get(0).errorCode()).isEqualTo(ErrorCode.SKILL_NAME_EXISTS.getCode());
        assertThat(result.items().get(0).errorMessage()).isNotBlank();
        verify(stagingService).markCommitResult(any(), eq(false), eq(OPERATOR));
        // 逐项结果回写候选索引，供刷新后定位失败项
        verify(candidateMapper).updateItemResult(eq(BATCH_ID), eq(1L),
                eq(com.dayixia.ai.skill.api.enums.SkillBatchItemStatus.CONFLICT),
                eq(ErrorCode.SKILL_NAME_EXISTS.getCode()), any());
    }

    @Test
    void commit_otherBusinessFailureIsItemFailed() {
        when(stagingService.requireCommittable(BATCH_ID, OPERATOR)).thenReturn(batch());
        when(candidateMapper.selectByBatchIdAndIds(BATCH_ID, List.of(1L)))
                .thenReturn(List.of(candidate(1L, "a", "a", "a")));
        when(packageReader.read(any(), eq("a")))
                .thenThrow(new BusinessException(ErrorCode.SKILL_PACKAGE_AMBIGUOUS));

        SkillBatchCommitResultVO result = commitService.commit(BATCH_ID, request("1"), OPERATOR);

        assertThat(result.items().get(0).status()).isEqualTo("FAILED");
        assertThat(result.items().get(0).errorCode())
                .isEqualTo(ErrorCode.SKILL_PACKAGE_AMBIGUOUS.getCode());
        assertThat(result.items().get(0).skill()).isNull();
        verify(packageWriter, never()).write(any(), any(), anyString(), anyBoolean());
    }

    @Test
    void commit_storageFailurePropagatesAndDoesNotFinishBatch() {
        when(stagingService.requireCommittable(BATCH_ID, OPERATOR)).thenReturn(batch());
        when(candidateMapper.selectByBatchIdAndIds(BATCH_ID, List.of(1L)))
                .thenReturn(List.of(candidate(1L, "a", "a", "a")));
        when(packageReader.read(any(), eq("a")))
                .thenThrow(new BusinessException(ErrorCode.SKILL_STORAGE_ERROR));

        assertThatThrownBy(() -> commitService.commit(BATCH_ID, request("1"), OPERATOR))
                .satisfies(thrown -> assertErrorCode(thrown, ErrorCode.SKILL_STORAGE_ERROR));

        verify(candidateMapper, never()).updateItemResult(anyString(), any(), any(), anyInt(), any());
        verify(stagingService, never()).markCommitResult(any(), anyBoolean(), anyLong());
    }

    @Test
    void commit_unchangedItemKeepsBatchCommitted() {
        when(stagingService.requireCommittable(BATCH_ID, OPERATOR)).thenReturn(batch());
        when(candidateMapper.selectByBatchIdAndIds(BATCH_ID, List.of(1L)))
                .thenReturn(List.of(candidate(1L, "a", "a", "a")));
        when(packageReader.read(any(), eq("a"))).thenReturn(pkg("a"));
        when(packageWriter.write(any(), any(), eq("a"), anyBoolean()))
                .thenReturn(new SkillWriteResult(skillVO(), false, false, List.of()));

        SkillBatchCommitResultVO result = commitService.commit(BATCH_ID, request("1"), OPERATOR);

        assertThat(result.items().get(0).status()).isEqualTo("UNCHANGED");
        assertThat(result.batchStatus()).isEqualTo("COMMITTED");
        verify(stagingService).markCommitResult(any(), eq(true), eq(OPERATOR));
    }

    private static void assertErrorCode(Throwable thrown, ErrorCode expected) {
        assertThat(thrown).isInstanceOf(BusinessException.class);
        assertThat(((BusinessException) thrown).getErrorCode()).isEqualTo(expected);
    }
}

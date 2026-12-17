package com.dayixia.ai.skill.service;

import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.api.model.SkillResyncResultVO;
import com.dayixia.ai.skill.domain.SkillFrontmatter;
import com.dayixia.ai.skill.domain.SkillPackage;
import com.dayixia.ai.skill.domain.SkillSourcePayload;
import com.dayixia.ai.skill.domain.SkillWriteResult;
import com.dayixia.ai.skill.converter.SkillVersionConverter;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.entity.AiSkillVersion;
import com.dayixia.ai.skill.importer.SkillPackageReader;
import com.dayixia.ai.skill.importer.source.SkillSourceStrategy;
import com.dayixia.ai.skill.importer.source.SkillSourceStrategyRegistry;
import com.dayixia.ai.skill.mapper.AiSkillMapper;
import com.dayixia.ai.skill.mapper.AiSkillVersionMapper;
import com.dayixia.ai.skill.staging.service.SkillStagingService;
import com.dayixia.ai.skill.staging.domain.StagedSource;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.OperatorProvider;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 重新同步编排测试（对应测试计划 2.2、2.5）：来源可同步判定、改名拒绝与暂存回收。
 *
 * <p>导入已改为「准备 → 勾选 → 提交」，本服务只剩单技能重新同步。
 */
@ExtendWith(MockitoExtension.class)
class SkillImportServiceTest {

    private static final String BATCH_ID = "0123456789abcdef0123456789abcdef";

    @Mock
    private SkillSourceStrategyRegistry strategyRegistry;
    @Mock
    private SkillStagingService stagingService;
    @Mock
    private SkillPackageReader packageReader;
    @Mock
    private SkillPackageWriter packageWriter;
    @Mock
    private SkillVersionConverter versionConverter;
    @Mock
    private SkillSourceStrategy strategy;
    @Mock
    private AiSkillMapper skillMapper;
    @Mock
    private AiSkillVersionMapper versionMapper;
    @Mock
    private OperatorProvider operatorProvider;

    private SkillImportService importService;

    private static AiSkill skill(SkillSourceType sourceType, String sourceUrl) {
        AiSkill skill = new AiSkill();
        skill.setId(1L);
        skill.setCurrentVersionId(10L);
        skill.setName("admin-page-builder");
        skill.setSourceType(sourceType);
        skill.setSourceUrl(sourceUrl);
        skill.setSourceRef("main");
        skill.setSourcePath("admin");
        return skill;
    }

    private static SkillPackage renamedPackage() {
        return new SkillPackage(new SkillFrontmatter("renamed-skill", "d", "", "{}"), "body", List.of(),
                List.of());
    }

    @BeforeEach
    void setUp() {
        importService = new SkillImportService(strategyRegistry, stagingService, packageReader, packageWriter,
                versionConverter, skillMapper, versionMapper, operatorProvider);
    }

    @Test
    void resync_uploadSourceIsNotSyncable() {
        AiSkill skill = skill(SkillSourceType.UPLOAD, "");
        when(skillMapper.selectDetailById(1L)).thenReturn(skill);

        assertThatThrownBy(() -> importService.resync(1L))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_SOURCE_NOT_SYNCABLE));
        verify(strategyRegistry, never()).get(any());
        verifyNoInteractions(stagingService);
    }

    @Test
    void resync_missingSkillIsNotFound() {
        when(skillMapper.selectDetailById(9L)).thenReturn(null);

        assertThatThrownBy(() -> importService.resync(9L))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_NOT_FOUND));
    }

    @Test
    void resync_strategyWithoutResyncSupportIsRejected() {
        AiSkill skill = skill(SkillSourceType.URL, "https://example.com/skills.zip");
        when(skillMapper.selectDetailById(1L)).thenReturn(skill);
        when(strategyRegistry.get(SkillSourceType.URL)).thenReturn(strategy);
        when(strategy.supportsResync()).thenReturn(false);

        assertThatThrownBy(() -> importService.resync(1L))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_SOURCE_NOT_SYNCABLE));
        verifyNoInteractions(stagingService);
    }

    @Test
    void resync_renamedContentIsRejectedAndStagingDiscarded() {
        AiSkill skill = skill(SkillSourceType.GITHUB, "https://github.com/dayixia/skills/tree/main/admin");
        Long ref = 17L;
        when(skillMapper.selectDetailById(1L)).thenReturn(skill);
        when(strategyRegistry.get(SkillSourceType.GITHUB)).thenReturn(strategy);
        when(strategy.supportsResync()).thenReturn(true);
        when(operatorProvider.currentUserId()).thenReturn(7L);
        when(stagingService.stageResync(skill, 7L)).thenReturn(new StagedSource(BATCH_ID,
                ref, new SkillSourcePayload(SkillSourceType.GITHUB, skill.getSourceUrl(), "main", "admin"),
                "skills.zip"));
        when(packageReader.read(ref, "admin")).thenReturn(renamedPackage());

        assertThatThrownBy(() -> importService.resync(1L))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_RESYNC_NAME_MISMATCH));
        verify(packageWriter, never()).write(any(), any(), anyString(), anyBoolean());
        verify(stagingService).discardResync(BATCH_ID);
    }

    @Test
    void resync_writesWithSourcePathAndReleasesStaging() {
        AiSkill skill = skill(SkillSourceType.GITHUB, "https://github.com/dayixia/skills/tree/main/admin");
        Long ref = 17L;
        SkillSourcePayload payload = new SkillSourcePayload(SkillSourceType.GITHUB, skill.getSourceUrl(), "main",
                "admin");
        SkillPackage pkg = new SkillPackage(new SkillFrontmatter("admin-page-builder", "d", "", "{}"), "body",
                List.of(), List.of());
        SkillWriteResult written = new SkillWriteResult(null, false, true, List.of());
        when(skillMapper.selectDetailById(1L)).thenReturn(skill);
        when(strategyRegistry.get(SkillSourceType.GITHUB)).thenReturn(strategy);
        when(strategy.supportsResync()).thenReturn(true);
        when(operatorProvider.currentUserId()).thenReturn(7L);
        when(stagingService.stageResync(skill, 7L))
                .thenReturn(new StagedSource(BATCH_ID, ref, payload, "skills.zip"));
        when(packageReader.read(ref, "admin")).thenReturn(pkg);
        when(packageWriter.write(pkg, payload, "admin", true, 7L)).thenReturn(written);

        SkillResyncResultVO result = importService.resync(1L);

        assertThat(result.changed()).isTrue();
        verify(stagingService).discardResync(BATCH_ID);
    }

    @Test
    void resync_unpublishedSkillUsesEditVersionSourceSnapshot() {
        AiSkill skill = skill(SkillSourceType.UPLOAD, "");
        skill.setCurrentVersionId(0L);
        AiSkillVersion edit = new AiSkillVersion();
        edit.setSourceType(SkillSourceType.GITHUB);
        edit.setSourceUrl("https://github.com/dayixia/skills/tree/main/admin");
        edit.setSourceRef("main");
        edit.setSourcePath("admin");
        Long packageResourceId = 17L;
        SkillSourcePayload payload = new SkillSourcePayload(SkillSourceType.GITHUB, edit.getSourceUrl(), "main",
                "admin");
        SkillPackage pkg = new SkillPackage(new SkillFrontmatter("admin-page-builder", "d", "", "{}"), "body",
                List.of(), List.of());
        when(skillMapper.selectDetailById(1L)).thenReturn(skill);
        when(versionMapper.selectEditBySkill(1L)).thenReturn(edit);
        doAnswer(invocation -> {
            AiSkillVersion source = invocation.getArgument(0);
            AiSkill target = invocation.getArgument(1);
            target.setSourceType(source.getSourceType());
            target.setSourceUrl(source.getSourceUrl());
            target.setSourceRef(source.getSourceRef());
            target.setSourcePath(source.getSourcePath());
            return null;
        }).when(versionConverter).applyVersionSource(edit, skill);
        when(strategyRegistry.get(SkillSourceType.GITHUB)).thenReturn(strategy);
        when(strategy.supportsResync()).thenReturn(true);
        when(operatorProvider.currentUserId()).thenReturn(7L);
        when(stagingService.stageResync(any(AiSkill.class), eq(7L)))
                .thenReturn(new StagedSource(BATCH_ID, packageResourceId, payload, "skills.zip"));
        when(packageReader.read(packageResourceId, "admin")).thenReturn(pkg);
        when(packageWriter.write(pkg, payload, "admin", true, 7L))
                .thenReturn(new SkillWriteResult(null, false, false, List.of()));

        importService.resync(1L);

        verify(versionConverter).applyVersionSource(edit, skill);
        verify(stagingService).stageResync(argThat(staged -> staged.getSourceType() == SkillSourceType.GITHUB
                && staged.getSourceUrl().equals(edit.getSourceUrl())), eq(7L));
    }

    @Test
    void resync_readFailureStillDiscardsStaging() {
        AiSkill skill = skill(SkillSourceType.GITHUB, "https://github.com/dayixia/skills/tree/main/admin");
        Long ref = 17L;
        when(skillMapper.selectDetailById(1L)).thenReturn(skill);
        when(strategyRegistry.get(SkillSourceType.GITHUB)).thenReturn(strategy);
        when(strategy.supportsResync()).thenReturn(true);
        when(operatorProvider.currentUserId()).thenReturn(7L);
        when(stagingService.stageResync(skill, 7L)).thenReturn(new StagedSource(BATCH_ID,
                ref, new SkillSourcePayload(SkillSourceType.GITHUB, skill.getSourceUrl(), "main", "admin"),
                "skills.zip"));
        when(packageReader.read(ref, "admin"))
                .thenThrow(new BusinessException(ErrorCode.SKILL_PACKAGE_AMBIGUOUS));

        assertThatThrownBy(() -> importService.resync(1L))
                .isInstanceOf(BusinessException.class);
        verify(stagingService).discardResync(BATCH_ID);
        verify(packageWriter, never()).write(any(), any(), anyString(), anyBoolean());
    }
}

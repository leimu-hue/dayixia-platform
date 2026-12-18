package com.dayixia.ai.skill.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.dayixia.ai.skill.api.SkillReferenceChecker;
import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.api.enums.SkillVersionStatus;
import com.dayixia.ai.skill.api.event.SkillDeletedEvent;
import com.dayixia.ai.skill.api.event.SkillDisabledEvent;
import com.dayixia.ai.skill.api.model.SkillPageQuery;
import com.dayixia.ai.skill.api.model.SkillResourceVO;
import com.dayixia.ai.skill.converter.SkillConverter;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.entity.AiSkillVersion;
import com.dayixia.ai.skill.impl.SkillVersionService;
import com.dayixia.ai.skill.mapper.AiSkillFileMapper;
import com.dayixia.ai.skill.mapper.AiSkillMapper;
import com.dayixia.ai.skill.mapper.AiSkillVersionMapper;
import com.dayixia.ai.skill.support.SkillLockTemplate;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SkillServiceTest {

    @Mock
    private AiSkillMapper skillMapper;
    @Mock
    private AiSkillFileMapper fileMapper;
    @Mock
    private AiSkillVersionMapper versionMapper;
    @Mock
    private SkillConverter converter;
    @Mock
    private SkillReferenceChecker skillReferenceChecker;
    @Mock
    private SkillVersionService versionService;
    @Mock
    private SkillLockTemplate lockTemplate;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private SkillService skillService;

    private static AiSkill skill(Long currentVersionId) {
        AiSkill skill = new AiSkill();
        skill.setId(1L);
        skill.setName("admin-page-builder");
        skill.setCurrentVersionId(currentVersionId);
        skill.setStatus(EnabledStatus.ENABLED);
        skill.setSourceType(SkillSourceType.UPLOAD);
        return skill;
    }

    @BeforeEach
    void setUp() {
        skillService = new SkillService(skillMapper, fileMapper, versionMapper, converter, skillReferenceChecker,
                versionService, lockTemplate, eventPublisher);
    }

    private void runLockedActions() {
        doAnswer(invocation -> {
            ((Runnable) invocation.getArgument(1)).run();
            return null;
        })
                .when(lockTemplate).executeInNewTransaction(anyLong(), any(Runnable.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void page_normalizesPagingAndIncludesEditVersionId() {
        Page<AiSkill> page = new Page<>(1, 100);
        AiSkill skill = skill(13L);
        page.setRecords(List.of(skill));
        page.setTotal(1);
        when(skillMapper.selectPageByCondition(any(), isNull(), isNull(), isNull())).thenReturn(page);
        AiSkillVersion edit = new AiSkillVersion();
        edit.setId(15L);
        edit.setSkillId(1L);
        edit.setFileCount(75);
        edit.setTotalSize(1024);
        when(versionMapper.selectEditVersionsBySkillIds(List.of(1L))).thenReturn(Map.of(1L, edit));
        when(converter.toVO(skill)).thenReturn(null);

        var result = skillService.page(new SkillPageQuery(0, 500, null, null, null));

        assertThat(result.page()).isEqualTo(1);
        assertThat(result.size()).isEqualTo(100);
        assertThat(skill.getEditVersionId()).isEqualTo(15L);
        verify(converter).toVO(skill);
    }

    @Test
    @SuppressWarnings("unchecked")
    void page_unpublishedSkillFallsBackToEditResourceSummary() {
        Page<AiSkill> page = new Page<>(1, 10);
        AiSkill skill = skill(0L);
        skill.setFileCount(0);
        skill.setTotalSize(0);
        page.setRecords(List.of(skill));
        page.setTotal(1);
        when(skillMapper.selectPageByCondition(any(), isNull(), isNull(), isNull())).thenReturn(page);
        AiSkillVersion edit = new AiSkillVersion();
        edit.setId(15L);
        edit.setSkillId(1L);
        edit.setFileCount(75);
        edit.setTotalSize(102400);
        when(versionMapper.selectEditVersionsBySkillIds(List.of(1L))).thenReturn(Map.of(1L, edit));
        when(converter.toVO(skill)).thenReturn(null);

        skillService.page(new SkillPageQuery(1, 10, null, null, null));

        assertThat(skill.getEditVersionId()).isEqualTo(15L);
        assertThat(skill.getFileCount()).isEqualTo(75);
        assertThat(skill.getTotalSize()).isEqualTo(102400);
    }

    @Test
    void detail_readsOnlyCurrentPublishedVersion() {
        AiSkill skill = skill(13L);
        AiSkillVersion version = new AiSkillVersion();
        version.setId(13L);
        version.setPublishStatus(SkillVersionStatus.PUBLISHED);
        when(skillMapper.selectDetailById(1L)).thenReturn(skill);
        when(versionMapper.selectById(13L)).thenReturn(version);
        AiSkillVersion edit = new AiSkillVersion();
        edit.setId(15L);
        when(versionMapper.selectEditVersionsBySkillIds(List.of(1L))).thenReturn(Map.of(1L, edit));
        when(fileMapper.selectByVersionId(13L)).thenReturn(List.of());
        when(versionService.readVersionEntry(1L, 13L)).thenReturn("# body");

        skillService.detail(1L);

        verify(converter).toDetailVO(skill, "# body", List.of());
        assertThat(skill.getEditVersionId()).isEqualTo(15L);
    }

    @Test
    void readResource_delegatesUsingCurrentVersionId() {
        AiSkill skill = skill(13L);
        AiSkillVersion version = new AiSkillVersion();
        version.setId(13L);
        version.setPublishStatus(SkillVersionStatus.PUBLISHED);
        SkillResourceVO expected = new SkillResourceVO("references/a.md", "body", 4);
        when(skillMapper.selectDetailById(1L)).thenReturn(skill);
        when(versionMapper.selectById(13L)).thenReturn(version);
        when(versionService.readVersionResource(1L, 13L, "/references/a.md")).thenReturn(expected);

        assertThat(skillService.readResource(1L, "/references/a.md")).isSameAs(expected);
    }

    @Test
    void changeStatus_invalidStatusIsRejectedBeforeLocking() {
        assertThatThrownBy(() -> skillService.changeStatus(1L, 5))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        verifyNoInteractions(lockTemplate);
    }

    @Test
    void changeStatus_disablingMountedSkillIsRejectedWithoutUpdateOrEvent() {
        runLockedActions();
        when(skillMapper.selectDetailById(1L)).thenReturn(skill(13L));
        when(skillReferenceChecker.countBySkillId(1L)).thenReturn(1L);

        assertThatThrownBy(() -> skillService.changeStatus(1L, 0))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_IN_USE_BY_AGENT));

        verify(skillMapper, never()).updateById(any(AiSkill.class));
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void changeStatus_disablingUnmountedSkillPublishesSpringEvent() {
        runLockedActions();
        when(skillMapper.selectDetailById(1L)).thenReturn(skill(13L));
        when(skillReferenceChecker.countBySkillId(1L)).thenReturn(0L);
        when(skillMapper.updateById(any(AiSkill.class))).thenReturn(1);

        skillService.changeStatus(1L, 0);

        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertThat(event.getValue()).isEqualTo(new SkillDisabledEvent(1L, "admin-page-builder"));
    }

    @Test
    void changeStatus_enablingSkillSkipsReferenceCheck() {
        runLockedActions();
        AiSkill skill = skill(13L);
        skill.setStatus(EnabledStatus.DISABLED);
        when(skillMapper.selectDetailById(1L)).thenReturn(skill);
        when(skillMapper.updateById(any(AiSkill.class))).thenReturn(1);

        skillService.changeStatus(1L, 1);

        verifyNoInteractions(skillReferenceChecker, eventPublisher);
    }

    @Test
    void delete_mountedSkillIsRejectedWithoutVersionCleanupOrEvent() {
        runLockedActions();
        when(skillMapper.selectDetailById(1L)).thenReturn(skill(13L));
        when(skillReferenceChecker.countBySkillId(1L)).thenReturn(1L);

        assertThatThrownBy(() -> skillService.delete(1L))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_IN_USE_BY_AGENT));

        verifyNoInteractions(versionService, eventPublisher);
        verify(skillMapper, never()).deleteById(1L);
    }

    @Test
    void delete_unmountedSkillCleansVersionsAndPublishesEvent() {
        runLockedActions();
        when(skillMapper.selectDetailById(1L)).thenReturn(skill(13L));
        when(skillReferenceChecker.countBySkillId(1L)).thenReturn(0L);
        when(skillMapper.deleteById(1L)).thenReturn(1);

        skillService.delete(1L);

        verify(versionService).cleanupAllVersions(1L);
        verify(eventPublisher).publishEvent(new SkillDeletedEvent(1L, "admin-page-builder"));
    }
}

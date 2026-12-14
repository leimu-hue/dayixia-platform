package com.dayixia.ai.skill.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.dayixia.ai.skill.api.SkillReferenceChecker;
import com.dayixia.ai.skill.api.enums.SkillSourceType;
import com.dayixia.ai.skill.api.model.SkillPageQuery;
import com.dayixia.ai.skill.api.model.SkillResourceVO;
import com.dayixia.ai.skill.converter.SkillConverter;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.entity.AiSkillFile;
import com.dayixia.ai.skill.importer.SkillPackageReader;
import com.dayixia.ai.skill.mapper.AiSkillFileMapper;
import com.dayixia.ai.skill.mapper.AiSkillMapper;
import com.dayixia.ai.skill.storage.ResourceSkillStorage;
import com.dayixia.ai.skill.support.SkillDigest;
import com.dayixia.ai.skill.support.SkillStorageCleaner;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.PageResult;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 技能管理服务行为测试（对应测试计划 2.6）。
 */
@ExtendWith(MockitoExtension.class)
class SkillServiceTest {

    @Mock
    private AiSkillMapper skillMapper;
    @Mock
    private AiSkillFileMapper fileMapper;
    @Mock
    private SkillConverter converter;
    @Mock
    private ResourceSkillStorage storage;
    @Mock
    private SkillStorageCleaner storageCleaner;
    @Mock
    private SkillReferenceChecker skillReferenceChecker;

    private SkillService skillService;

    private static AiSkill skill(byte[] entryContent) {
        AiSkill skill = new AiSkill();
        skill.setId(1L);
        skill.setName("admin-page-builder");
        skill.setResourceId(17L);
        skill.setEntrySize(entryContent.length);
        skill.setEntrySha256(SkillDigest.sha256(entryContent));
        skill.setStatus(EnabledStatus.ENABLED);
        skill.setSourceType(SkillSourceType.UPLOAD);
        return skill;
    }

    @BeforeEach
    void setUp() {
        skillService = new SkillService(skillMapper, fileMapper, converter, storage, storageCleaner,
                skillReferenceChecker);
    }

    @Test
    @SuppressWarnings("unchecked")
    void page_normalizesPagingAndFilters() {
        Page<AiSkill> page = new Page<>(1, 100);
        page.setTotal(0);
        when(skillMapper.selectPageByCondition(any(), eq("admin"), eq(EnabledStatus.ENABLED),
                eq(SkillSourceType.GITHUB))).thenReturn(page);

        PageResult<?> result = skillService.page(new SkillPageQuery(0, 500, "admin", 1, "GITHUB"));

        assertThat(result.page()).isEqualTo(1);
        assertThat(result.size()).isEqualTo(100);
        ArgumentCaptor<IPage<AiSkill>> captor = ArgumentCaptor.forClass(IPage.class);
        verify(skillMapper).selectPageByCondition(captor.capture(), eq("admin"), eq(EnabledStatus.ENABLED),
                eq(SkillSourceType.GITHUB));
        assertThat(captor.getValue().getCurrent()).isEqualTo(1);
        assertThat(captor.getValue().getSize()).isEqualTo(100);
    }

    @Test
    void page_unknownSourceTypeIsParamInvalid() {
        assertThatThrownBy(() -> skillService.page(new SkillPageQuery(1, 10, null, null, "GITEE")))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.PARAM_INVALID));
        verify(skillMapper, never()).selectPageByCondition(any(), any(), any(), any());
    }

    @Test
    void detail_missingSkillIsNotFound() {
        when(skillMapper.selectDetailById(9L)).thenReturn(null);

        assertThatThrownBy(() -> skillService.detail(9L))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_NOT_FOUND));
    }

    @Test
    void detail_readsEntryFromStorageAndVerifiesDigest() {
        byte[] content = "# 指令".getBytes(UTF_8);
        AiSkill skill = skill(content);
        when(skillMapper.selectDetailById(1L)).thenReturn(skill);
        when(fileMapper.selectBySkillId(1L)).thenReturn(List.of());
        when(storage.readVerified(17L, SkillPackageReader.ENTRY_FILE, content.length,
                SkillDigest.sha256(content))).thenReturn(content);

        skillService.detail(1L);

        verify(converter).toDetailVO(skill, "# 指令", List.of());
    }

    @Test
    void detail_rejectsTamperedEntry() {
        byte[] content = "# 指令".getBytes(UTF_8);
        AiSkill skill = skill(content);
        when(skillMapper.selectDetailById(1L)).thenReturn(skill);
        when(fileMapper.selectBySkillId(1L)).thenReturn(List.of());
        when(storage.readVerified(17L, SkillPackageReader.ENTRY_FILE, content.length,
                SkillDigest.sha256(content)))
                .thenThrow(new BusinessException(ErrorCode.SKILL_STORAGE_ERROR, "SKILL.md"));

        assertThatThrownBy(() -> skillService.detail(1L))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_STORAGE_ERROR));
    }

    @Test
    void readResource_stripsLeadingSlashAndReturnsText() {
        byte[] content = "# 表格".getBytes(UTF_8);
        AiSkill skill = skill("# 指令".getBytes(UTF_8));
        AiSkillFile file = new AiSkillFile();
        file.setPath("references/table.md");
        file.setSize(content.length);
        file.setSha256(SkillDigest.sha256(content));
        when(skillMapper.selectDetailById(1L)).thenReturn(skill);
        when(fileMapper.selectBySkillId(1L)).thenReturn(List.of(file));
        when(storage.readVerified(17L, "references/table.md", content.length, SkillDigest.sha256(content)))
                .thenReturn(content);

        SkillResourceVO vo = skillService.readResource(1L, "/references/table.md");

        assertThat(vo.path()).isEqualTo("references/table.md");
        assertThat(vo.content()).isEqualTo("# 表格");
        assertThat(vo.size()).isEqualTo(content.length);
    }

    @Test
    void changeStatus_invalidStatusIsParamInvalid() {
        assertThatThrownBy(() -> skillService.changeStatus(1L, 5))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.PARAM_INVALID));
        verify(skillMapper, never()).updateById(any(AiSkill.class));
    }

    @Test
    void delete_removesIndexRowsAndSchedulesDirectoryCleanup() {
        AiSkill skill = skill("# 指令".getBytes(UTF_8));
        when(skillMapper.selectDetailById(1L)).thenReturn(skill);
        when(skillMapper.deleteById(1L)).thenReturn(1);

        skillService.delete(1L);

        verify(fileMapper).deleteBySkillId(1L);
        verify(storageCleaner).requestDelete(17L);
    }

    @Test
    void update_onlyWritesProvidedFields() {
        AiSkill skill = skill("# 指令".getBytes(UTF_8));
        when(skillMapper.selectDetailById(1L)).thenReturn(skill);
        when(skillMapper.updateById(any(AiSkill.class))).thenReturn(1);

        skillService.update(1L, new com.dayixia.ai.skill.api.model.SkillUpdateRequest("新描述", null, 10));

        ArgumentCaptor<AiSkill> captor = ArgumentCaptor.forClass(AiSkill.class);
        verify(skillMapper).updateById(captor.capture());
        assertThat(captor.getValue().getDescription()).isEqualTo("新描述");
        assertThat(captor.getValue().getWhenToUse()).isNull();
        assertThat(captor.getValue().getSort()).isEqualTo(10);
    }

    @Test
    void page_nullFiltersArePassedThrough() {
        when(skillMapper.selectPageByCondition(any(), isNull(), isNull(), isNull()))
                .thenReturn(new Page<>(1, 10));

        skillService.page(new SkillPageQuery(null, null, null, null, null));

        verify(skillMapper).selectPageByCondition(any(), isNull(), isNull(), isNull());
    }
}

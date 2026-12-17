package com.dayixia.ai.skill.impl;

import com.dayixia.ai.skill.api.model.SkillCatalogItemVO;
import com.dayixia.ai.skill.api.SkillVersionQuery;
import com.dayixia.ai.skill.api.model.SkillPublishedSummary;
import com.dayixia.ai.skill.api.model.SkillVersionDefinition;
import com.dayixia.ai.skill.api.model.SkillVersionFileVO;
import com.dayixia.ai.skill.converter.SkillConverter;
import com.dayixia.ai.skill.converter.SkillVersionConverter;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.entity.AiSkillFile;
import com.dayixia.ai.skill.mapper.AiSkillMapper;
import com.dayixia.ai.skill.service.SkillContentRenderer;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.enums.EnabledStatus;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 运行契约测试（对应测试计划 2.7）：挂载集合、启用状态与资源读取校验。
 */
@ExtendWith(MockitoExtension.class)
class SkillCatalogServiceTest {

    @Mock
    private AiSkillMapper skillMapper;
    @Mock
    private SkillVersionQuery versionQuery;
    @Mock
    private SkillContentRenderer renderer;
    @Mock
    private SkillVersionConverter converter;

    private SkillCatalogService catalogService;

    private static AiSkill skill(EnabledStatus status) {
        AiSkill skill = new AiSkill();
        skill.setId(1L);
        skill.setName("admin-page-builder");
        skill.setDescription("desc");
        skill.setCurrentVersionId(13L);
        skill.setStatus(status);
        return skill;
    }

    @BeforeEach
    void setUp() {
        catalogService = new SkillCatalogService(skillMapper, versionQuery, renderer, converter);
    }

    @Test
    void listEnabled_emptyMountsReturnsEmptyWithoutQuery() {
        assertThat(catalogService.listEnabled(Set.of())).isEmpty();
        verifyNoInteractions(versionQuery);
    }

    @Test
    void listEnabled_mapsRowsToCatalogItems() {
        SkillCatalogItemVO item = new SkillCatalogItemVO("admin-page-builder", "desc");
        SkillPublishedSummary summary = new SkillPublishedSummary(1L, "admin-page-builder", "desc", 0, 13L, 1);
        when(versionQuery.listEnabledPublishedByNames(Set.of("admin-page-builder"))).thenReturn(List.of(summary));
        when(converter.toCatalogItem(summary)).thenReturn(item);

        assertThat(catalogService.listEnabled(Set.of("admin-page-builder"))).containsExactly(item);
    }

    @Test
    void loadEnabled_unmountedNameIsNotFound() {
        assertThatThrownBy(() -> catalogService.loadEnabled("admin-page-builder", Set.of("other")))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_NOT_FOUND));
        verify(skillMapper, never()).selectByName(any());
    }

    @Test
    void loadEnabled_invalidNameIsNotFound() {
        assertThatThrownBy(() -> catalogService.loadEnabled("Admin_Page", Set.of("Admin_Page")))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_NOT_FOUND));
    }

    @Test
    void loadEnabled_disabledSkillIsNotAvailable() {
        when(skillMapper.selectByName("admin-page-builder")).thenReturn(skill(EnabledStatus.DISABLED));

        assertThatThrownBy(() -> catalogService.loadEnabled("admin-page-builder", Set.of("admin-page-builder")))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_NOT_AVAILABLE));
    }

    @Test
    void loadEnabled_convertsVersionFilesWithMapStructConverter() {
        AiSkill skill = skill(EnabledStatus.ENABLED);
        SkillVersionFileVO sourceFile = new SkillVersionFileVO("references/guide.md", 24, "sha256");
        AiSkillFile file = new AiSkillFile();
        when(skillMapper.selectByName("admin-page-builder")).thenReturn(skill);
        when(versionQuery.loadVersionDefinition(13L)).thenReturn(
                new SkillVersionDefinition(1L, 13L, "admin-page-builder", 1, "desc", "", Map.of(),
                        "# 指令", List.of(sourceFile)));
        when(converter.toSkillFile(1L, sourceFile)).thenReturn(file);

        assertThat(catalogService.loadEnabled("admin-page-builder", Set.of("admin-page-builder")).files())
                .containsExactly(file);
        verify(converter).toSkillFile(1L, sourceFile);
    }

    @Test
    void renderForNames_deduplicatesAndRendersEachSkillOnce() {
        AiSkill skill = skill(EnabledStatus.ENABLED);
        when(skillMapper.selectByName("admin-page-builder")).thenReturn(skill);
        when(versionQuery.loadVersionDefinition(13L)).thenReturn(
                new SkillVersionDefinition(1L, 13L, "admin-page-builder", 1, "desc", "", Map.of(),
                        "# 指令", List.of()));
        when(renderer.renderSkillContent(any())).thenReturn("<skill_content/>");

        String rendered = catalogService.renderForNames(
                List.of("admin-page-builder", "admin-page-builder"), Set.of("admin-page-builder"));

        assertThat(rendered).isEqualTo("<skill_content/>");
        verify(renderer, times(1)).renderSkillContent(any());
    }

    @Test
    void renderForNames_overTenSkillsIsParamInvalid() {
        List<String> names = List.of("s1", "s2", "s3", "s4", "s5", "s6", "s7", "s8", "s9", "s10", "s11");

        assertThatThrownBy(() -> catalogService.renderForNames(names, Set.of("s1")))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.PARAM_INVALID));
    }

    @Test
    void readResource_traversalPathIsNotFound() {
        assertThatThrownBy(() -> catalogService.readResource("admin-page-builder", "../secret.md",
                Set.of("admin-page-builder")))
                .isInstanceOf(BusinessException.class)
                .satisfies(thrown -> assertThat(((BusinessException) thrown).getErrorCode())
                        .isEqualTo(ErrorCode.SKILL_NOT_FOUND));
        verifyNoInteractions(skillMapper, versionQuery);
    }

    @Test
    void checkByIds_returnsEnabledFlag() {
        AiSkill skill = skill(EnabledStatus.ENABLED);
        when(skillMapper.selectAvailabilityByIds(List.of(1L))).thenReturn(List.of(skill));

        assertThat(catalogService.checkByIds(List.of(1L)).get(1L).available()).isTrue();
    }

    @Test
    void lockForReference_locksInAscendingOrder() {
        catalogService.lockForReference(List.of(3L, 1L, 2L));

        var inOrder = inOrder(skillMapper);
        inOrder.verify(skillMapper).lockById(1L);
        inOrder.verify(skillMapper).lockById(2L);
        inOrder.verify(skillMapper).lockById(3L);
    }
}

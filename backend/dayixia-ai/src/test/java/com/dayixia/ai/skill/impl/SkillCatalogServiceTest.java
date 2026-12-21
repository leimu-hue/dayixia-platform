package com.dayixia.ai.skill.impl;

import com.dayixia.ai.skill.api.SkillVersionQuery;
import com.dayixia.ai.skill.api.model.SkillCatalogItemVO;
import com.dayixia.ai.skill.api.model.SkillPublishedSummary;
import com.dayixia.ai.skill.converter.SkillVersionConverter;
import com.dayixia.ai.skill.entity.AiSkill;
import com.dayixia.ai.skill.mapper.AiSkillMapper;
import com.dayixia.common.enums.EnabledStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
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
        catalogService = new SkillCatalogService(skillMapper, versionQuery, converter);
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

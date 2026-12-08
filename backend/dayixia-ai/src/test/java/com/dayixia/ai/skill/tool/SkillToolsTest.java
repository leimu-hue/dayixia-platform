package com.dayixia.ai.skill.tool;

import com.dayixia.ai.skill.service.SkillCatalogService;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * 技能工具测试（对应测试计划 2.7）：未挂载、未启用与资源缺失的稳定错误文本。
 */
@ExtendWith(MockitoExtension.class)
class SkillToolsTest {

    private static final String NAME = "admin-page-builder";

    @Mock
    private SkillCatalogService catalogService;

    private SkillTools tools;

    @BeforeEach
    void setUp() {
        tools = new SkillTools(catalogService, Set.of(NAME));
    }

    @Test
    void skill_unmountedNameReturnsMountedError() {
        String text = tools.skill("other-skill");

        assertThat(text).isEqualTo("Error: skill \"other-skill\" is not mounted for this agent");
        verify(catalogService, never()).renderForNames(any(), any());
    }

    @Test
    void skill_mountedNameReturnsRenderedContent() {
        when(catalogService.renderForNames(List.of(NAME), Set.of(NAME))).thenReturn("<skill_content/>");

        assertThat(tools.skill(NAME)).isEqualTo("<skill_content/>");
    }

    @Test
    void skill_disabledSkillReturnsNotEnabledError() {
        when(catalogService.renderForNames(List.of(NAME), Set.of(NAME)))
                .thenThrow(new BusinessException(ErrorCode.SKILL_NOT_AVAILABLE));

        assertThat(tools.skill(NAME)).isEqualTo("Error: skill \"" + NAME + "\" is not enabled");
    }

    @Test
    void skill_unknownSkillReturnsUnavailableError() {
        when(catalogService.renderForNames(List.of(NAME), Set.of(NAME)))
                .thenThrow(new BusinessException(ErrorCode.SKILL_NOT_FOUND, NAME));

        assertThat(tools.skill(NAME)).isEqualTo("Error: skill \"" + NAME + "\" is unknown or no longer available");
    }

    @Test
    void skillResource_missingResourceReturnsResourceError() {
        when(catalogService.readResource(NAME, "references/missing.md", Set.of(NAME)))
                .thenThrow(new BusinessException(ErrorCode.SKILL_NOT_FOUND, "references/missing.md"));

        assertThat(tools.skillResource(NAME, "references/missing.md"))
                .isEqualTo("Error: resource \"references/missing.md\" is not available for skill \"" + NAME + "\"");
    }

    @Test
    void skillResource_unmountedNameIsRejected() {
        assertThat(tools.skillResource("other-skill", "references/a.md"))
                .isEqualTo("Error: skill \"other-skill\" is not mounted for this agent");
        verify(catalogService, never()).readResource(any(), any(), eq(Set.of(NAME)));
    }

    @Test
    void skillResource_returnsText() {
        when(catalogService.readResource(NAME, "references/a.md", Set.of(NAME))).thenReturn("# 表格");

        assertThat(tools.skillResource(NAME, "references/a.md")).isEqualTo("# 表格");
    }
}

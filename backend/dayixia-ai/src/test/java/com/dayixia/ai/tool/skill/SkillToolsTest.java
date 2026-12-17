package com.dayixia.ai.tool.skill;

import com.dayixia.ai.skill.api.SkillCatalog;
import com.dayixia.ai.tool.support.ToolContexts;
import com.dayixia.ai.tool.workspace.Workspace;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ToolContext;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * 技能工具测试（对应测试计划 2.7）：未挂载、未启用、资源缺失与上下文缺失的稳定错误文本。
 */
@ExtendWith(MockitoExtension.class)
class SkillToolsTest {

    private static final String NAME = "admin-page-builder";

    @Mock
    private SkillCatalog catalog;

    private SkillTools tools;
    private ToolContext context;

    @BeforeEach
    void setUp() {
        tools = new SkillTools(catalog);
        Workspace workspace = new Workspace(1L, "session-1", Path.of("workspaces", "1", "session-1"));
        context = ToolContexts.of(workspace, Set.of(NAME), 7L);
    }

    @Test
    void skill_unmountedNameReturnsMountedError() {
        String text = tools.skill("other-skill", context);

        assertThat(text).isEqualTo("Error: skill \"other-skill\" is not mounted for this agent");
        verify(catalog, never()).renderForNames(any(), any());
    }

    @Test
    void skill_mountedNameReturnsRenderedContent() {
        when(catalog.renderForNames(List.of(NAME), Set.of(NAME))).thenReturn("<skill_content/>");

        assertThat(tools.skill(NAME, context)).isEqualTo("<skill_content/>");
    }

    @Test
    void skill_disabledSkillReturnsNotEnabledError() {
        when(catalog.renderForNames(List.of(NAME), Set.of(NAME)))
                .thenThrow(new BusinessException(ErrorCode.SKILL_NOT_AVAILABLE));

        assertThat(tools.skill(NAME, context)).isEqualTo("Error: skill \"" + NAME + "\" is not enabled");
    }

    @Test
    void skill_unknownSkillReturnsUnavailableError() {
        when(catalog.renderForNames(List.of(NAME), Set.of(NAME)))
                .thenThrow(new BusinessException(ErrorCode.SKILL_NOT_FOUND, NAME));

        assertThat(tools.skill(NAME, context)).isEqualTo("Error: skill \"" + NAME + "\" is unknown or no longer available");
    }

    @Test
    void skill_missingContextFailsClosed() {
        assertThat(tools.skill(NAME, new ToolContext(new HashMap<>(Map.of()))))
                .isEqualTo("Error: SYSTEM_BUSY tool execution failed");
        verify(catalog, never()).renderForNames(any(), any());
    }

    @Test
    void skillResource_missingResourceReturnsResourceError() {
        when(catalog.readResource(NAME, "references/missing.md", Set.of(NAME)))
                .thenThrow(new BusinessException(ErrorCode.SKILL_NOT_FOUND, "references/missing.md"));

        assertThat(tools.skillResource(NAME, "references/missing.md", context))
                .isEqualTo("Error: resource \"references/missing.md\" is not available for skill \"" + NAME + "\"");
    }

    @Test
    void skillResource_unmountedNameIsRejected() {
        assertThat(tools.skillResource("other-skill", "references/a.md", context))
                .isEqualTo("Error: skill \"other-skill\" is not mounted for this agent");
        verify(catalog, never()).readResource(any(), any(), eq(Set.of(NAME)));
    }

    @Test
    void skillResource_returnsText() {
        when(catalog.readResource(NAME, "references/a.md", Set.of(NAME))).thenReturn("# 表格");

        assertThat(tools.skillResource(NAME, "references/a.md", context)).isEqualTo("# 表格");
    }
}

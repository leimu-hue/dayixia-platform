package com.dayixia.ai.tool.skill;

import com.dayixia.ai.tool.sandbox.SandboxResolver;
import com.dayixia.ai.tool.support.SkillUseRecorder;
import com.dayixia.ai.skill.api.model.SkillUseMeta;
import com.dayixia.ai.tool.support.ToolContexts;
import com.dayixia.ai.workspace.api.SessionSkillCatalog;
import com.dayixia.ai.workspace.api.model.SkillLoadResult;
import com.dayixia.ai.workspace.api.model.SkillResourceResult;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ToolContext;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * 技能工具测试：未挂载、未启用、资源缺失、上下文缺失与版本元信息记录。
 */
@ExtendWith(MockitoExtension.class)
class SkillToolsTest {

    private static final String NAME = "admin-page-builder";

    @Mock
    private SessionSkillCatalog catalog;

    private SkillTools tools;
    private ToolContext context;
    private SkillUseRecorder recorder;

    @TempDir
    Path root;

    @BeforeEach
    void setUp() {
        tools = new SkillTools(catalog);
        recorder = new SkillUseRecorder();
        context = ToolContexts.of(new SandboxResolver(root.toString()).resolve(1L, 1L), Set.of(NAME),
                501L, recorder);
    }

    @Test
    void skill_unmountedNameReturnsMountedError() {
        String text = tools.skill("other-skill", context);

        assertThat(text).isEqualTo("Error: skill \"other-skill\" is not mounted for this agent");
        verifyNoInteractions(catalog);
    }

    @Test
    void skill_mountedNameReturnsRenderedContentAndRecordsUsage() {
        SkillUseMeta usage = new SkillUseMeta(1L, NAME, 13L, 2, "digest", "");
        when(catalog.loadForSession(501L, NAME, Set.of(NAME)))
                .thenReturn(new SkillLoadResult("<skill_content/>", usage));

        assertThat(tools.skill(NAME, context)).isEqualTo("<skill_content/>");
        assertThat(recorder.drain()).isEqualTo(usage);
    }

    @Test
    void skill_disabledSkillReturnsNotEnabledError() {
        when(catalog.loadForSession(501L, NAME, Set.of(NAME)))
                .thenThrow(new BusinessException(ErrorCode.SKILL_NOT_AVAILABLE));

        assertThat(tools.skill(NAME, context)).isEqualTo("Error: skill \"" + NAME + "\" is not enabled");
        assertThat(recorder.drain()).isNull();
    }

    @Test
    void skill_unknownSkillReturnsUnavailableError() {
        when(catalog.loadForSession(501L, NAME, Set.of(NAME)))
                .thenThrow(new BusinessException(ErrorCode.SKILL_NOT_FOUND, NAME));

        assertThat(tools.skill(NAME, context)).isEqualTo("Error: skill \"" + NAME + "\" is unknown or no longer available");
    }

    @Test
    void skill_missingContextFailsClosed() {
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> tools.skill(NAME, new ToolContext(new HashMap<>(Map.of()))))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> org.assertj.core.api.Assertions.assertThat(e.getErrorCode())
                                .isEqualTo(ErrorCode.SYSTEM_BUSY));
        verifyNoInteractions(catalog);
    }

    @Test
    void skill_missingSessionIdFailsClosed() {
        ToolContext noSession = ToolContexts.of(new SandboxResolver(root.toString()).resolve(1L, 1L),
                Set.of(NAME));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> tools.skill(NAME, noSession))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> org.assertj.core.api.Assertions.assertThat(e.getErrorCode())
                                .isEqualTo(ErrorCode.SYSTEM_BUSY));
        verifyNoInteractions(catalog);
    }

    @Test
    void skillResource_missingResourceReturnsResourceError() {
        when(catalog.readResourceForSession(501L, NAME, "references/missing.md", Set.of(NAME)))
                .thenThrow(new BusinessException(ErrorCode.SKILL_NOT_FOUND, "references/missing.md"));

        assertThat(tools.skillResource(NAME, "references/missing.md", context))
                .isEqualTo("Error: resource \"references/missing.md\" is not available for skill \"" + NAME + "\"");
    }

    @Test
    void skillResource_unmountedNameIsRejected() {
        assertThat(tools.skillResource("other-skill", "references/a.md", context))
                .isEqualTo("Error: skill \"other-skill\" is not mounted for this agent");
        verify(catalog, never()).readResourceForSession(any(), any(), any(), eq(Set.of(NAME)));
    }

    @Test
    void skillResource_returnsTextAndRecordsPathUsage() {
        SkillUseMeta usage = new SkillUseMeta(1L, NAME, 13L, 2, "digest", "references/a.md");
        when(catalog.readResourceForSession(501L, NAME, "references/a.md", Set.of(NAME)))
                .thenReturn(new SkillResourceResult("# 表格", usage));

        assertThat(tools.skillResource(NAME, "references/a.md", context)).isEqualTo("# 表格");
        assertThat(recorder.drain()).isEqualTo(usage);
    }
}

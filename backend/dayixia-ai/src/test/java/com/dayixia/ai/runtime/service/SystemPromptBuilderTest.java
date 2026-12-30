package com.dayixia.ai.runtime.service;

import com.dayixia.ai.agent.api.model.AgentCompactionConfig;
import com.dayixia.ai.runtime.api.model.ChatRoundRequest;
import com.dayixia.ai.workspace.api.SessionSkillCatalog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 系统提示词构建测试：角色说明、条件工作区说明与技能目录顺序。
 */
@ExtendWith(MockitoExtension.class)
class SystemPromptBuilderTest {

    @Mock
    private SessionSkillCatalog sessionSkillCatalog;

    private ChatRoundRequest request(String systemPrompt, List<String> toolKeys, List<String> skills,
                                     String projectName) {
        return new ChatRoundRequest(1L, 2L, "agent", systemPrompt, 3L, "model", toolKeys, skills,
                4L, 5L, projectName, AgentCompactionConfig.defaultConfig());
    }

    @Test
    void workspaceToolsAppendWorkspaceBlockAfterRoleBeforeSkillCatalog() {
        when(sessionSkillCatalog.renderCatalog(1L, List.of("demo-skill")))
                .thenReturn("Available skills: demo-skill");
        SystemPromptBuilder builder = new SystemPromptBuilder(sessionSkillCatalog);

        String prompt = builder.build(request("  You are an agent.  ", List.of("read_file"), List.of("demo-skill"),
                "示例项目"));

        assertThat(prompt)
                .startsWith("You are an agent.\n\n## 当前工作区")
                .contains("「示例项目」")
                .contains("相对于项目工作区根目录")
                .contains("\"/\" 分隔")
                .contains("绝对路径、盘符、反斜杠以及 \".\" 或 \"..\"")
                .contains("省略 path 参数或传入空字符串")
                .contains("目录列表或文件查找工具")
                .endsWith("\n\nAvailable skills: demo-skill");
    }

    @Test
    void skillOnlyToolsSkipWorkspaceBlock() {
        when(sessionSkillCatalog.renderCatalog(1L, List.of("demo-skill")))
                .thenReturn("Available skills: demo-skill");
        SystemPromptBuilder builder = new SystemPromptBuilder(sessionSkillCatalog);

        String prompt = builder.build(request("You are an agent.", List.of("skill", "skill_resource"),
                List.of("demo-skill"), "示例项目"));

        assertThat(prompt).isEqualTo("You are an agent.\n\nAvailable skills: demo-skill");
        assertThat(prompt).doesNotContain("当前工作区");
    }

    @Test
    void workspaceBlockUsesGenericNameWhenProjectNameBlankAndNeverLeaksPaths() {
        SystemPromptBuilder builder = new SystemPromptBuilder(sessionSkillCatalog);

        String prompt = builder.build(request("role", List.of("grep"), List.of(), "  "));

        assertThat(prompt).contains("当前项目");
        assertThat(prompt).doesNotContain("100", "{userId}", "{projectId}", "C:\\", "/home/");
        verifyNoInteractions(sessionSkillCatalog);
    }

    @Test
    void emptyBaseAndNoToolsReturnsEmptyPrompt() {
        SystemPromptBuilder builder = new SystemPromptBuilder(sessionSkillCatalog);

        String prompt = builder.build(request("   ", List.of(), List.of(), null));

        assertThat(prompt).isEmpty();
    }
}

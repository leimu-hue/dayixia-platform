package com.dayixia.ai.runtime.service;

import com.dayixia.ai.runtime.api.model.ChatRoundRequest;
import com.dayixia.ai.workspace.api.SessionSkillCatalog;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * 系统提示词构建器：按“智能体角色说明 → 条件工作区说明 → 技能目录”顺序组装。
 */
@Component
@RequiredArgsConstructor
public class SystemPromptBuilder {

    private static final Set<String> WORKSPACE_FILE_TOOLS = Set.of(
            "read_file", "write_file", "edit_file", "find_files", "grep", "list_dir");

    private static final String WORKSPACE_TEMPLATE = """
            ## 当前工作区
            当前项目为「%s」。所有文件路径均相对于项目工作区根目录，并使用 "/" 分隔。禁止使用绝对路径、盘符、反斜杠以及 "." 或 ".." 路径段。访问工作区根目录时省略 path 参数或传入空字符串，不要传入 "."。查阅文件结构前优先使用目录列表或文件查找工具。""";

    private final SessionSkillCatalog sessionSkillCatalog;

    /**
     * 构建本轮系统提示词。
     *
     * @param request 运行时请求
     * @return 最终系统提示词
     */
    public String build(ChatRoundRequest request) {
        if (request == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        String base = request.systemPrompt() == null ? "" : request.systemPrompt().strip();
        if (!base.isEmpty()) {
            builder.append(base);
        }
        if (hasWorkspaceTool(request.toolKeys())) {
            appendBlock(builder, workspaceBlock(request.projectName()));
        }
        String catalog = "";
        if (request.sessionId() != null && !request.skillNames().isEmpty()) {
            catalog = sessionSkillCatalog.renderCatalog(request.sessionId(), request.skillNames());
            catalog = catalog == null ? "" : catalog.strip();
        }
        if (!catalog.isEmpty()) {
            appendBlock(builder, catalog);
        }
        return builder.toString();
    }

    private static boolean hasWorkspaceTool(List<String> toolKeys) {
        if (toolKeys == null || toolKeys.isEmpty()) {
            return false;
        }
        for (String toolKey : toolKeys) {
            if (toolKey != null && WORKSPACE_FILE_TOOLS.contains(toolKey)) {
                return true;
            }
        }
        return false;
    }

    private static String workspaceBlock(String projectName) {
        String name = projectName == null || projectName.isBlank() ? "当前项目" : projectName.strip();
        return WORKSPACE_TEMPLATE.formatted(name);
    }

    private static void appendBlock(StringBuilder builder, String block) {
        if (block == null || block.isBlank()) {
            return;
        }
        if (!builder.isEmpty()) {
            builder.append("\n\n");
        }
        builder.append(block);
    }
}

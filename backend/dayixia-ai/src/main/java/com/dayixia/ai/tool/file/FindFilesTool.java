package com.dayixia.ai.tool.file;

import com.dayixia.ai.tool.config.ToolProperties;
import com.dayixia.ai.tool.support.FileTraversal;
import com.dayixia.ai.tool.support.GlobMatcher;
import com.dayixia.ai.tool.support.ToolContexts;
import com.dayixia.ai.tool.support.ToolRunner;
import com.dayixia.ai.tool.workspace.Workspace;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * find_files：按 glob 查找会话工作区中的文件，返回相对路径。
 */
@Component
@RequiredArgsConstructor
public class FindFilesTool {

    private static final int MAX_WALK_DEPTH = 20;

    private final ToolProperties properties;

    /**
     * 查找文件。
     *
     * @param glob    匹配模式，支持 {@code *}、{@code ?}、{@code **}、{@code [abc]}
     * @param path    起始目录，默认会话根
     * @param context 工具上下文（工作区由服务端注入）
     * @return 相对路径列表或稳定英文错误
     */
    @Tool(name = "find_files", description = "Find files by glob pattern in the session workspace.")
    public String findFiles(
            @ToolParam(description = "Glob pattern such as **/*.md") String glob,
            @ToolParam(required = false, description = "Directory relative to the session workspace root") String path,
            ToolContext context) {
        return ToolRunner.run("find_files", () -> {
            Workspace workspace = ToolContexts.workspace(context);
            Pattern pattern = GlobMatcher.compile(glob);
            Path base = workspace.resolve(path == null || path.isBlank() ? "" : path);
            if (!Files.isDirectory(base)) {
                return "No files matched.";
            }
            List<String> matches = new ArrayList<>();
            boolean[] truncated = {false};
            FileTraversal.walk(base, MAX_WALK_DEPTH, properties.maxSearchFiles(), file -> {
                String relative = workspace.relativize(file);
                if (!pattern.matcher(relative).matches()) {
                    return true;
                }
                if (matches.size() >= properties.maxResults()) {
                    truncated[0] = true;
                    return false;
                }
                matches.add(relative);
                return true;
            });
            if (matches.isEmpty()) {
                return "No files matched.";
            }
            matches.sort(String::compareTo);
            StringBuilder result = new StringBuilder(String.join("\n", matches));
            if (truncated[0]) {
                result.append("\n[truncated]");
            }
            return result.toString();
        });
    }
}

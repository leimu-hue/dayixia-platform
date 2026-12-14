package com.dayixia.ai.tool.file;

import com.dayixia.ai.tool.config.ToolProperties;
import com.dayixia.ai.tool.support.ToolContexts;
import com.dayixia.ai.tool.support.ToolRunner;
import com.dayixia.ai.tool.workspace.Workspace;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * list_dir：列出会话工作区中的目录与文件。
 */
@Component
@RequiredArgsConstructor
public class ListDirTool {

    private final ToolProperties properties;

    /**
     * 列目录。
     *
     * @param path    相对会话根的路径，默认会话根
     * @param depth   遍历深度，默认 1
     * @param context 工具上下文（工作区由服务端注入）
     * @return 目录清单或稳定英文错误
     */
    @Tool(name = "list_dir", description = "List directories and files in the session workspace.")
    public String listDir(
            @ToolParam(required = false, description = "Directory relative to the session workspace root") String path,
            @ToolParam(required = false, description = "Listing depth, default 1") Integer depth,
            ToolContext context) {
        return ToolRunner.run("list_dir", () -> {
            Workspace workspace = ToolContexts.workspace(context);
            int requested = depth == null ? 1 : depth;
            if (requested < 1) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "depth");
            }
            int maxDepth = Math.min(requested, properties.maxListDepth());
            Path base = workspace.resolve(path == null || path.isBlank() ? "" : path);
            if (!Files.exists(base)) {
                return "Directory not found.";
            }
            if (!Files.isDirectory(base)) {
                throw new BusinessException(ErrorCode.AGENT_TOOL_FILE_NOT_FOUND);
            }
            List<String> directories = new ArrayList<>();
            List<String> files = new ArrayList<>();
            boolean[] truncated = {false};
            Files.walkFileTree(base, Set.of(), maxDepth, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    if (!dir.equals(base)) {
                        if (directories.size() + files.size() >= properties.maxResults()) {
                            truncated[0] = true;
                            return FileVisitResult.TERMINATE;
                        }
                        directories.add(workspace.relativize(dir) + "/");
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    // 到达最大深度时，目录由 visitFile 回调而不是 preVisitDirectory
                    if (attrs.isDirectory()) {
                        if (directories.size() + files.size() >= properties.maxResults()) {
                            truncated[0] = true;
                            return FileVisitResult.TERMINATE;
                        }
                        directories.add(workspace.relativize(file) + "/");
                        return FileVisitResult.CONTINUE;
                    }
                    if (!attrs.isRegularFile()) {
                        return FileVisitResult.CONTINUE;
                    }
                    if (directories.size() + files.size() >= properties.maxResults()) {
                        truncated[0] = true;
                        return FileVisitResult.TERMINATE;
                    }
                    files.add(workspace.relativize(file) + " (" + attrs.size() + " bytes)");
                    return FileVisitResult.CONTINUE;
                }
            });
            if (directories.isEmpty() && files.isEmpty()) {
                return "Directory is empty.";
            }
            directories.sort(String::compareTo);
            files.sort(String::compareTo);
            StringBuilder result = new StringBuilder();
            for (String directory : directories) {
                result.append("d ").append(directory).append('\n');
            }
            for (String file : files) {
                result.append("f ").append(file).append('\n');
            }
            String text = result.toString().stripTrailing();
            return truncated[0] ? text + "\n[truncated]" : text;
        });
    }
}

package com.dayixia.ai.tool.file;

import com.dayixia.ai.tool.config.ToolProperties;
import com.dayixia.ai.tool.support.*;
import com.dayixia.ai.tool.workspace.Workspace;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import com.google.re2j.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * grep：在会话工作区中搜索文本内容，返回 {@code path:line: content}。
 *
 * <p>默认字面量匹配；{@code regex=true} 时使用 RE2/J 线性时间匹配，并按截止时间中断扫描。
 */
@Component
@RequiredArgsConstructor
public class GrepTool {

    private static final int MAX_WALK_DEPTH = 20;
    private static final int MAX_LITERAL_LENGTH = 1024;
    private static final int MAX_LINE_LENGTH = 500;

    private final ToolProperties properties;

    private static boolean matchesLine(String line, String literal, Pattern compiled, boolean useRegex) {
        if (useRegex) {
            return compiled.matcher(line).find();
        }
        return line.contains(literal);
    }

    private static String truncateLine(String line) {
        return line.length() <= MAX_LINE_LENGTH ? line : line.substring(0, MAX_LINE_LENGTH);
    }

    /**
     * 搜索内容。
     *
     * @param pattern 搜索文本或正则
     * @param glob    文件过滤模式，可选
     * @param path    起始目录，默认会话根
     * @param regex   是否按正则匹配，默认 false
     * @param context 工具上下文（工作区由服务端注入）
     * @return 命中列表或稳定英文错误
     */
    @Tool(name = "grep", description = "Search text content in the session workspace; returns path:line: content.")
    public String grep(
            @ToolParam(description = "Literal text, or a RE2 regular expression when regex is true") String pattern,
            @ToolParam(required = false, description = "Glob pattern to filter files") String glob,
            @ToolParam(required = false, description = "Directory relative to the session workspace root") String path,
            @ToolParam(required = false, description = "Treat pattern as a regular expression") Boolean regex,
            ToolContext context) {
        return ToolRunner.run("grep", () -> {
            Workspace workspace = ToolContexts.workspace(context);
            boolean useRegex = Boolean.TRUE.equals(regex);
            String literal = pattern == null ? "" : pattern;
            Pattern compiled = useRegex ? RegexSupport.compile(pattern, properties.regexMaxLength()) : null;
            if (!useRegex && (literal.isBlank() || literal.length() > MAX_LITERAL_LENGTH)) {
                throw new BusinessException(ErrorCode.AGENT_TOOL_PATTERN_INVALID);
            }
            var filePattern = glob == null || glob.isBlank() ? null : GlobMatcher.compile(glob);
            Path base = workspace.resolve(path == null || path.isBlank() ? "" : path);
            if (!Files.isDirectory(base)) {
                return "No matches found.";
            }
            long deadline = System.nanoTime() + properties.regexTimeout().toNanos();
            List<String> matches = new ArrayList<>();
            boolean[] truncated = {false};
            boolean[] timedOut = {false};
            FileTraversal.walk(base, MAX_WALK_DEPTH, properties.maxSearchFiles(), file -> {
                String relative = workspace.relativize(file);
                if (filePattern != null && !filePattern.matcher(relative).matches()) {
                    return true;
                }
                try {
                    if (Files.size(file) > properties.maxFileSizeBytes()) {
                        return true;
                    }
                    byte[] bytes = Files.readAllBytes(file);
                    if (TextFileSupport.isBinary(bytes)) {
                        return true;
                    }
                    String text;
                    try {
                        text = TextFileSupport.decodeUtf8(bytes);
                    } catch (BusinessException e) {
                        return true;
                    }
                    List<String> lines = TextFileSupport.lines(text);
                    for (int i = 0; i < lines.size(); i++) {
                        if (System.nanoTime() > deadline) {
                            timedOut[0] = true;
                            return false;
                        }
                        String line = lines.get(i);
                        if (!matchesLine(line, literal, compiled, useRegex)) {
                            continue;
                        }
                        if (matches.size() >= properties.maxResults()) {
                            truncated[0] = true;
                            return false;
                        }
                        matches.add(relative + ":" + (i + 1) + ": " + truncateLine(line));
                    }
                } catch (IOException e) {
                    throw new BusinessException(ErrorCode.AGENT_WORKSPACE_ERROR, e);
                }
                return true;
            });
            if (timedOut[0]) {
                throw new BusinessException(ErrorCode.AGENT_TOOL_REGEX_TIMEOUT);
            }
            if (matches.isEmpty()) {
                return "No matches found.";
            }
            StringBuilder result = new StringBuilder(String.join("\n", matches));
            if (truncated[0]) {
                result.append("\n[truncated]");
            }
            return result.toString();
        });
    }
}

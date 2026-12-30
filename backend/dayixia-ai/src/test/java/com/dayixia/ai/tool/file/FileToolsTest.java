package com.dayixia.ai.tool.file;

import com.dayixia.ai.tool.config.ToolProperties;
import com.dayixia.ai.tool.support.ToolContexts;
import com.dayixia.ai.tool.sandbox.Sandbox;
import com.dayixia.ai.tool.sandbox.SandboxResolver;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;

import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 文件工具测试（对应测试计划 2.11）：读写、按行分页、精确替换、查找、搜索与列目录。
 */
class FileToolsTest {

    @TempDir
    Path root;

    private ToolContext context;
    private ReadFileTool readTool;
    private WriteFileTool writeTool;
    private EditFileTool editTool;
    private FindFilesTool findTool;
    private GrepTool grepTool;
    private ListDirTool listTool;

    @BeforeEach
    void setUp() {
        ToolProperties properties = ToolProperties.defaults();
        readTool = new ReadFileTool(properties);
        writeTool = new WriteFileTool(properties);
        editTool = new EditFileTool(properties);
        findTool = new FindFilesTool(properties);
        grepTool = new GrepTool(properties);
        listTool = new ListDirTool(properties);
        Sandbox workspace = new SandboxResolver(root.toString()).resolve(1L, 1L);
        context = ToolContexts.of(workspace, Set.of("admin-page-builder"));
    }

    @Test
    void writeThenReadRoundTrip() {
        assertThat(writeTool.writeFile("notes/a.md", "line1\nline2\nline3", context))
                .isEqualTo("Wrote 17 bytes to notes/a.md.");
        assertThat(readTool.readFile("notes/a.md", null, null, context)).isEqualTo("line1\nline2\nline3");
    }

    @Test
    void readPagesByOffsetAndLimit() {
        writeTool.writeFile("notes/a.md", "line1\nline2\nline3", context);

        assertThat(readTool.readFile("notes/a.md", 2, 1, context))
                .isEqualTo("[lines 2-2 of 3]\nline2\n[truncated]");
    }

    @Test
    void readMissingFileReturnsStableError() {
        assertThatThrownBy(() -> readTool.readFile("notes/missing.md", null, null, context))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_TOOL_FILE_NOT_FOUND));
    }

    @Test
    void readRejectsTraversalPath() {
        assertThatThrownBy(() -> readTool.readFile("../secret.md", null, null, context))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_WORKSPACE_PATH_INVALID));
    }

    @Test
    void readWithoutContextFailsClosed() {
        assertThatThrownBy(() -> readTool.readFile("notes/a.md", null, null, new ToolContext(Map.of())))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SYSTEM_BUSY));
    }

    @Test
    void editReplacesSingleOccurrence() {
        writeTool.writeFile("a.txt", "hello world", context);

        assertThat(editTool.editFile("a.txt", "world", "there", null, context))
                .isEqualTo("Replaced 1 occurrence(s) in a.txt.");
        assertThat(readTool.readFile("a.txt", null, null, context)).isEqualTo("hello there");
    }

    @Test
    void editMultipleMatchesRequiresReplaceAll() {
        writeTool.writeFile("a.txt", "a a", context);

        assertThatThrownBy(() -> editTool.editFile("a.txt", "a", "b", false, context))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_TOOL_EDIT_MULTIPLE_MATCH));
        assertThat(editTool.editFile("a.txt", "a", "b", true, context))
                .isEqualTo("Replaced 2 occurrence(s) in a.txt.");
        assertThat(readTool.readFile("a.txt", null, null, context)).isEqualTo("b b");
    }

    @Test
    void editNoMatchAndEmptyOldStringReturnStableErrors() {
        writeTool.writeFile("a.txt", "hello", context);

        assertThatThrownBy(() -> editTool.editFile("a.txt", "missing", "x", null, context))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_TOOL_EDIT_NO_MATCH));
        assertThatThrownBy(() -> editTool.editFile("a.txt", "", "x", null, context))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.AGENT_TOOL_EDIT_EMPTY_OLD));
    }

    @Test
    void findFilesMatchesGlob() {
        writeTool.writeFile("notes/a.md", "a", context);
        writeTool.writeFile("notes/b.txt", "b", context);

        assertThat(findTool.findFiles("**/*.md", null, context)).isEqualTo("notes/a.md");
    }

    @Test
    void findFilesNoMatchReturnsStableText() {
        assertThat(findTool.findFiles("**/*.md", null, context)).isEqualTo("No files matched.");
    }

    @Test
    void grepReturnsPathLineAndContent() {
        writeTool.writeFile("notes/a.md", "alpha\nbeta", context);

        assertThat(grepTool.grep("beta", null, null, null, context)).isEqualTo("notes/a.md:2: beta");
    }

    @Test
    void grepSupportsRe2Regex() {
        writeTool.writeFile("notes/a.md", "alpha\nbeta", context);

        assertThat(grepTool.grep("^be.*", null, null, true, context)).isEqualTo("notes/a.md:2: beta");
    }

    @Test
    void grepNoMatchReturnsStableText() {
        assertThat(grepTool.grep("missing", null, null, null, context)).isEqualTo("No matches found.");
    }

    @Test
    void listDirShowsDirectoriesFirst() {
        writeTool.writeFile("notes/a.md", "hello", context);

        assertThat(listTool.listDir(null, null, context)).isEqualTo("d notes/");
        assertThat(listTool.listDir(null, 2, context)).isEqualTo("d notes/\nf notes/a.md (5 bytes)");
    }

    @Test
    void listDirMissingDirectoryReturnsStableText() {
        assertThat(listTool.listDir("missing", null, context)).isEqualTo("Directory not found.");
    }

    @Test
    void toolCallbackSchemaExcludesContextAndCallReceivesIt() {
        ToolCallback[] callbacks = MethodToolCallbackProvider.builder()
                .toolObjects(readTool)
                .build()
                .getToolCallbacks();

        assertThat(callbacks).hasSize(1);
        assertThat(callbacks[0].getToolDefinition().inputSchema())
                .contains("\"path\"")
                .doesNotContain("context");

        writeTool.writeFile("a.md", "hello", context);
        // 默认结果转换器把字符串按 JSON 序列化，因此返回带引号
        assertThat(callbacks[0].call("{\"path\":\"a.md\"}", context)).isEqualTo("\"hello\"");
    }
}

package com.dayixia.ai.tool.file;

import com.dayixia.ai.tool.config.ToolProperties;
import com.dayixia.ai.tool.support.ToolContexts;
import com.dayixia.ai.tool.workspace.Workspace;
import com.dayixia.ai.tool.workspace.WorkspaceResolver;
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
        ToolProperties properties = new ToolProperties(null, null, null, null, null, null, null);
        readTool = new ReadFileTool(properties);
        writeTool = new WriteFileTool(properties);
        editTool = new EditFileTool(properties);
        findTool = new FindFilesTool(properties);
        grepTool = new GrepTool(properties);
        listTool = new ListDirTool(properties);
        Workspace workspace = new WorkspaceResolver(root.toString()).resolve(1L, "session-1");
        context = ToolContexts.of(workspace, Set.of("admin-page-builder"), 9L);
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
        assertThat(readTool.readFile("notes/missing.md", null, null, context))
                .isEqualTo("Error: AGENT_TOOL_FILE_NOT_FOUND file not found");
    }

    @Test
    void readRejectsTraversalPath() {
        assertThat(readTool.readFile("../secret.md", null, null, context))
                .isEqualTo("Error: AGENT_WORKSPACE_PATH_INVALID path is invalid");
    }

    @Test
    void readWithoutContextFailsClosed() {
        assertThat(readTool.readFile("notes/a.md", null, null, new ToolContext(Map.of())))
                .isEqualTo("Error: SYSTEM_BUSY tool execution failed");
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

        assertThat(editTool.editFile("a.txt", "a", "b", false, context))
                .isEqualTo("Error: AGENT_TOOL_EDIT_MULTIPLE_MATCH old_string occurs multiple times");
        assertThat(editTool.editFile("a.txt", "a", "b", true, context))
                .isEqualTo("Replaced 2 occurrence(s) in a.txt.");
        assertThat(readTool.readFile("a.txt", null, null, context)).isEqualTo("b b");
    }

    @Test
    void editNoMatchAndEmptyOldStringReturnStableErrors() {
        writeTool.writeFile("a.txt", "hello", context);

        assertThat(editTool.editFile("a.txt", "missing", "x", null, context))
                .isEqualTo("Error: AGENT_TOOL_EDIT_NO_MATCH old_string was not found");
        assertThat(editTool.editFile("a.txt", "", "x", null, context))
                .isEqualTo("Error: AGENT_TOOL_EDIT_EMPTY_OLD old_string must not be empty");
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

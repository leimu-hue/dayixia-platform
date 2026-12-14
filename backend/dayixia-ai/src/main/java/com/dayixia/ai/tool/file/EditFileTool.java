package com.dayixia.ai.tool.file;

import com.dayixia.ai.tool.config.ToolProperties;
import com.dayixia.ai.tool.support.AtomicFileWriter;
import com.dayixia.ai.tool.support.TextFileSupport;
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

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * edit_file：按精确字符串替换文件内容，允许跨行，不做正则替换。
 */
@Component
@RequiredArgsConstructor
public class EditFileTool {

    private final ToolProperties properties;

    private static String replaceFirst(String text, String oldString, String newString) {
        int index = text.indexOf(oldString);
        return text.substring(0, index) + newString + text.substring(index + oldString.length());
    }

    /**
     * 替换文件中的文本。
     *
     * @param path       相对会话根的路径
     * @param oldString  待替换文本，不能为空
     * @param newString  替换后的文本
     * @param replaceAll 多处命中时是否全部替换
     * @param context    工具上下文（工作区由服务端注入）
     * @return 替换结果或稳定英文错误
     */
    @Tool(name = "edit_file", description = "Replace an exact string in a workspace text file; can span lines.")
    public String editFile(
            @ToolParam(description = "Path relative to the session workspace root") String path,
            @ToolParam(description = "Exact text to replace") String oldString,
            @ToolParam(description = "Replacement text") String newString,
            @ToolParam(required = false, description = "Replace every occurrence when true") Boolean replaceAll,
            ToolContext context) {
        return ToolRunner.run("edit_file", () -> {
            Workspace workspace = ToolContexts.workspace(context);
            if (oldString == null || oldString.isEmpty()) {
                throw new BusinessException(ErrorCode.AGENT_TOOL_EDIT_EMPTY_OLD);
            }
            Path target = workspace.resolve(path);
            String text = TextFileSupport.readText(target, properties.maxFileSizeBytes());
            int occurrences = TextFileSupport.countOccurrences(text, oldString);
            if (occurrences == 0) {
                throw new BusinessException(ErrorCode.AGENT_TOOL_EDIT_NO_MATCH);
            }
            boolean all = Boolean.TRUE.equals(replaceAll);
            if (occurrences > 1 && !all) {
                throw new BusinessException(ErrorCode.AGENT_TOOL_EDIT_MULTIPLE_MATCH);
            }
            String replacement = newString == null ? "" : newString;
            String updated = all ? text.replace(oldString, replacement)
                    : replaceFirst(text, oldString, replacement);
            byte[] bytes = updated.getBytes(StandardCharsets.UTF_8);
            if (bytes.length > properties.maxFileSizeBytes()) {
                throw new BusinessException(ErrorCode.AGENT_TOOL_FILE_TOO_LARGE);
            }
            AtomicFileWriter.write(target, bytes);
            int replaced = all ? occurrences : 1;
            return "Replaced " + replaced + " occurrence(s) in " + workspace.relativize(target) + ".";
        });
    }
}

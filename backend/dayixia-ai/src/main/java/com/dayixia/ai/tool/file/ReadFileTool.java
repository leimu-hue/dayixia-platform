package com.dayixia.ai.tool.file;

import com.dayixia.ai.tool.config.ToolProperties;
import com.dayixia.ai.tool.support.TextFileSupport;
import com.dayixia.ai.tool.support.ToolContexts;
import com.dayixia.ai.tool.support.ToolRunner;
import com.dayixia.ai.tool.sandbox.Sandbox;
import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.List;

/**
 * read_file：读取会话工作区中的 UTF-8 文本，按行分页。
 */
@Component
@RequiredArgsConstructor
public class ReadFileTool {

    private final ToolProperties properties;

    /**
     * 读取文本文件的一段行。
     *
     * @param path    相对会话根的路径
     * @param offset  起始行，1 起始，默认 1
     * @param limit   读取行数，默认 400
     * @param context 工具上下文（工作区由服务端注入）
     * @return 文本片段或稳定英文错误
     */
    @Tool(name = "read_file", description = "Read a UTF-8 text file from the session workspace, paged by lines.")
    public String readFile(
            @ToolParam(description = "Path relative to the session workspace root") String path,
            @ToolParam(required = false, description = "First line to read, 1-based") Integer offset,
            @ToolParam(required = false, description = "Number of lines to read") Integer limit,
            ToolContext context) {
        return ToolRunner.run("read_file", () -> {
            Sandbox sandbox = ToolContexts.sandbox(context);
            int start = offset == null ? 1 : offset;
            if (start < 1) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "offset");
            }
            int maxLines = properties.maxReadLines();
            int size = limit == null ? maxLines : limit;
            if (size < 1) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "limit");
            }
            size = Math.min(size, maxLines);
            Path target = sandbox.resolve(path);
            String text = TextFileSupport.readText(target, properties.maxFileSizeBytes());
            if (text.isEmpty()) {
                return "";
            }
            List<String> lines = TextFileSupport.lines(text);
            int total = lines.size();
            if (start == 1 && size >= total) {
                return text;
            }
            if (start > total) {
                return "";
            }
            int from = start;
            int to = Math.min(start + size - 1, total);
            StringBuilder result = new StringBuilder();
            result.append("[lines ").append(from).append('-').append(to).append(" of ").append(total).append("]");
            for (int i = from - 1; i < to; i++) {
                result.append('\n').append(lines.get(i));
            }
            if (to < total) {
                result.append("\n[truncated]");
            }
            return result.toString();
        });
    }
}

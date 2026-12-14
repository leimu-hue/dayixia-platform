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
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * write_file：创建或覆盖会话工作区中的文本文件，自动创建父目录并原子写入。
 */
@Component
@RequiredArgsConstructor
public class WriteFileTool {

    private final ToolProperties properties;

    /**
     * 写入文件。
     *
     * @param path    相对会话根的路径
     * @param content 文件内容
     * @param context 工具上下文（工作区由服务端注入）
     * @return 写入结果或稳定英文错误
     */
    @Tool(name = "write_file", description = "Create or overwrite a UTF-8 text file in the session workspace.")
    public String writeFile(
            @ToolParam(description = "Path relative to the session workspace root") String path,
            @ToolParam(description = "Full file content") String content,
            ToolContext context) {
        return ToolRunner.run("write_file", () -> {
            Workspace workspace = ToolContexts.workspace(context);
            byte[] bytes = content == null ? new byte[0] : content.getBytes(StandardCharsets.UTF_8);
            if (bytes.length > properties.maxFileSizeBytes()) {
                throw new BusinessException(ErrorCode.AGENT_TOOL_FILE_TOO_LARGE);
            }
            Path target = workspace.resolve(path);
            if (Files.isDirectory(target)) {
                throw new BusinessException(ErrorCode.AGENT_TOOL_FILE_NOT_FOUND);
            }
            AtomicFileWriter.write(target, bytes);
            return "Wrote " + TextFileSupport.utf8Length(content == null ? "" : content)
                    + " bytes to " + workspace.relativize(target) + ".";
        });
    }
}

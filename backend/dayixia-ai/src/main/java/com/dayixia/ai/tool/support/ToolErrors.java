package com.dayixia.ai.tool.support;

import com.dayixia.common.ErrorCode;

/**
 * 工具返回给模型的稳定英文错误文本。
 *
 * <p>格式固定为 {@code Error: <code> <message>}；不返回绝对路径、堆栈或文件内容。
 */
public final class ToolErrors {

    private ToolErrors() {
    }

    /**
     * 按错误码生成稳定英文短句。
     *
     * @param errorCode 错误码
     * @return 可直接返回给模型的文本
     */
    public static String of(ErrorCode errorCode) {
        return "Error: " + errorCode.name() + " " + messageOf(errorCode);
    }

    private static String messageOf(ErrorCode errorCode) {
        return switch (errorCode) {
            case AGENT_WORKSPACE_PATH_INVALID -> "path is invalid";
            case AGENT_TOOL_GLOB_INVALID -> "invalid glob pattern";
            case AGENT_TOOL_PATTERN_INVALID -> "invalid pattern";
            case AGENT_TOOL_EDIT_EMPTY_OLD -> "old_string must not be empty";
            case AGENT_TOOL_FILE_NOT_FOUND -> "file not found";
            case AGENT_TOOL_FILE_TOO_LARGE -> "file is too large";
            case AGENT_TOOL_BINARY_UNSUPPORTED -> "binary file is not supported";
            case AGENT_TOOL_EDIT_NO_MATCH -> "old_string was not found";
            case AGENT_TOOL_EDIT_MULTIPLE_MATCH -> "old_string occurs multiple times";
            case AGENT_TOOL_REGEX_TIMEOUT -> "regex search timed out";
            case AGENT_TOOL_TIMEOUT -> "tool execution timed out";
            case AGENT_WORKSPACE_ERROR -> "workspace operation failed";
            case PARAM_INVALID -> "invalid argument";
            default -> "tool execution failed";
        };
    }
}

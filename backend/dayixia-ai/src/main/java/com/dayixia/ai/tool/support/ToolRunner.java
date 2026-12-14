package com.dayixia.ai.tool.support;

import com.dayixia.common.ErrorCode;
import com.dayixia.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.util.concurrent.Callable;

/**
 * 工具执行包装：预期失败转稳定英文短句，基础设施错误记录日志后统一降级。
 *
 * <p>不向模型返回堆栈、绝对路径或文件内容。
 */
@Slf4j
public final class ToolRunner {

    private ToolRunner() {
    }

    /**
     * 执行工具逻辑并转换异常。
     *
     * @param toolName 工具名，仅用于日志
     * @param action   工具逻辑
     * @return 工具文本
     */
    public static String run(String toolName, Callable<String> action) {
        try {
            return action.call();
        } catch (BusinessException e) {
            if (e.getErrorCode() == ErrorCode.SYSTEM_BUSY) {
                log.error("Tool context failure tool={}", toolName);
            } else {
                log.warn("Tool expected failure tool={} errorCode={}", toolName, e.getErrorCode());
            }
            return ToolErrors.of(e.getErrorCode());
        } catch (IOException e) {
            log.error("Tool workspace operation failed tool={}", toolName, e);
            return ToolErrors.of(ErrorCode.AGENT_WORKSPACE_ERROR);
        } catch (Exception e) {
            log.error("Tool execution failed tool={}", toolName, e);
            return ToolErrors.of(ErrorCode.SYSTEM_BUSY);
        }
    }
}

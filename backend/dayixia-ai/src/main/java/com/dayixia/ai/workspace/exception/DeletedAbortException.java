package com.dayixia.ai.workspace.exception;

/**
 * 项目在导入过程中被删除或不存在时用于中止流程的内部异常。
 */
public final class DeletedAbortException extends RuntimeException {

    public DeletedAbortException() {
        super(null, null, false, false);
    }
}

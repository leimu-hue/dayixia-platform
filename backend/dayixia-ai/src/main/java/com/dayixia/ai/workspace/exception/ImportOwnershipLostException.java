package com.dayixia.ai.workspace.exception;

/**
 * 项目导入任务当前持有者已失权（状态变化或凭证被替换）时用于中止旧执行者的内部异常。
 *
 * <p>失权后旧持有者不得写回状态，也不得清理共享导入暂存目录。
 */
public final class ImportOwnershipLostException extends RuntimeException {

    public ImportOwnershipLostException() {
        super(null, null, false, false);
    }
}

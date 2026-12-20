package com.dayixia.ai.workspace.exception;

import com.dayixia.common.ErrorCode;

/**
 * 项目导入失败时携带错误码与摘要的内部异常。
 */
public final class ImportFailureException extends RuntimeException {

    private final ErrorCode errorCode;
    private final String detail;

    /**
     * 构造导入失败异常。
     *
     * @param errorCode 失败错误码
     * @param detail    失败摘要
     */
    public ImportFailureException(ErrorCode errorCode, String detail) {
        super(detail, null, false, false);
        this.errorCode = errorCode;
        this.detail = detail;
    }

    /**
     * 取失败错误码。
     *
     * @return 失败错误码
     */
    public ErrorCode errorCode() {
        return errorCode;
    }

    /**
     * 取失败摘要。
     *
     * @return 失败摘要
     */
    public String detail() {
        return detail;
    }
}

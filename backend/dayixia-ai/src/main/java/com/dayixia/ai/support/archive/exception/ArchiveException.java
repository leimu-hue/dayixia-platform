package com.dayixia.ai.support.archive.exception;

import com.dayixia.ai.support.archive.enums.Kind;

/**
 * 归档处理失败时抛出的异常。
 */
public class ArchiveException extends RuntimeException {

    private final Kind kind;

    /**
     * 创建归档处理异常。
     *
     * @param kind   异常类别
     * @param detail 异常原因
     */
    public ArchiveException(Kind kind, String detail) {
        super(detail);
        this.kind = kind;
    }

    /**
     * 创建带原始异常的归档处理异常。
     *
     * @param kind   异常类别
     * @param detail 异常原因
     * @param cause  原始异常
     */
    public ArchiveException(Kind kind, String detail, Throwable cause) {
        super(detail, cause);
        this.kind = kind;
    }

    /**
     * 获取异常类别。
     *
     * @return 异常类别
     */
    public Kind kind() {
        return kind;
    }
}

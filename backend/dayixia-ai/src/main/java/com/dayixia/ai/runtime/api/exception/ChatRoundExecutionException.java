package com.dayixia.ai.runtime.api.exception;

import com.dayixia.ai.runtime.api.model.ModelUsage;
import com.dayixia.common.exception.BusinessException;

import java.util.List;

/**
 * 运行时失败异常：携带失败前已完成模型调用的用量明细与原业务错误。
 */
public class ChatRoundExecutionException extends RuntimeException {

    /**
     * 失败对应的原业务错误。
     */
    private final BusinessException businessException;
    /**
     * 失败前已完成模型调用的用量明细。
     */
    private final List<ModelUsage> usages;

    /**
     * 构造运行时失败异常。
     *
     * @param businessException 原业务错误
     * @param usages            失败前已完成模型调用的用量明细，可为 null
     */
    public ChatRoundExecutionException(BusinessException businessException, List<ModelUsage> usages) {
        super(businessException.getMessage(), businessException);
        this.businessException = businessException;
        this.usages = usages == null ? List.of() : List.copyOf(usages);
    }

    /**
     * 取原业务错误。
     *
     * @return 原业务错误
     */
    public BusinessException businessException() {
        return businessException;
    }

    /**
     * 取失败前已完成模型调用的用量明细。
     *
     * @return 用量明细（不可变列表）
     */
    public List<ModelUsage> usages() {
        return usages;
    }
}

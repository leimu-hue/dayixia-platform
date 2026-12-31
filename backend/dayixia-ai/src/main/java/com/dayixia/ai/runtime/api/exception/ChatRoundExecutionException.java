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
     * 本轮由会话顾问落库的用户输入消息 ID；尚未落库时为 null。
     */
    private final Long userMessageId;

    /**
     * 构造运行时失败异常。
     *
     * @param businessException 原业务错误
     * @param usages            失败前已完成模型调用的用量明细，可为 null
     * @param userMessageId     本轮用户输入消息 ID，可为 null
     */
    public ChatRoundExecutionException(BusinessException businessException, List<ModelUsage> usages,
                                       Long userMessageId) {
        super(businessException.getMessage(), businessException);
        this.businessException = businessException;
        this.usages = usages == null ? List.of() : List.copyOf(usages);
        this.userMessageId = userMessageId;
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

    /**
     * 取本轮用户输入消息 ID。
     *
     * @return 用户输入消息 ID；尚未落库返回 null
     */
    public Long userMessageId() {
        return userMessageId;
    }
}

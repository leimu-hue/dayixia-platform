package com.dayixia.message.api.enums;

/**
 * 消息业务类型。
 */
public enum MessageBizType {

    /**
     * 新用户待审核通知（发给管理员）。
     */
    USER_REVIEW_PENDING("USER_REVIEW_PENDING"),
    /**
     * 账号审核通过通知（发给被审核用户）。
     */
    USER_APPROVED("USER_APPROVED");

    private final String code;

    MessageBizType(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}

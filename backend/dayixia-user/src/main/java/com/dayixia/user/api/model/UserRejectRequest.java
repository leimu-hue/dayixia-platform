package com.dayixia.user.api.model;

/**
 * 管理端审核驳回请求。
 *
 * @param reason 驳回原因，去除首尾空白后 1–200 字
 */
public record UserRejectRequest(String reason) {
}

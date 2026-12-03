package com.dayixia.common;

/**
 * 当前操作人契约（审计字段自动填充用）。
 *
 * <p>与具体登录实现解耦：实现方只允许读线程内登录上下文，
 * 不得抛出业务异常，避免打断写库链路；无登录态返回 0（系统）。
 */
public interface OperatorProvider {

    /**
     * 获取当前操作人 ID。
     *
     * @return 当前登录用户 ID；无登录态返回 0
     */
    Long currentUserId();
}

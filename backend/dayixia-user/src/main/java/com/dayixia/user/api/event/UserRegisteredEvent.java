package com.dayixia.user.api.event;

/**
 * 用户注册成功事件（事务提交后发布）。
 *
 * @param userId   用户 ID
 * @param username 用户名
 * @param email    邮箱
 */
public record UserRegisteredEvent(Long userId, String username, String email) {
}

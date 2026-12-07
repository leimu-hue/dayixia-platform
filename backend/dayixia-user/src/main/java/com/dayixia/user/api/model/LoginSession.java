package com.dayixia.user.api.model;

/**
 * 登录会话：用户资料与两枚令牌明文。
 *
 * <p>令牌仅供 Web 层写入 HttpOnly Cookie，不得进入任何响应体、日志或缓存。
 */
public record LoginSession(UserProfileVO user, String accessToken, String refreshToken) {
}

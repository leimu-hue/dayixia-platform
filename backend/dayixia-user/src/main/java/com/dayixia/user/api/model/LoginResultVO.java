package com.dayixia.user.api.model;

/**
 * 注册 / 登录 / 续期的响应体：只回用户资料。
 *
 * <p>令牌不进入响应体，由服务端写入 HttpOnly Cookie 下发。
 */
public record LoginResultVO(UserProfileVO user) {
}

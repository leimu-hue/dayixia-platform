package com.dayixia.user.impl.security.token;

import com.dayixia.user.entity.SysUser;

/**
 * 刷新令牌轮换结果：本次续期对应的账号与新签发的刷新令牌明文。
 *
 * @param user            刷新令牌所属账号
 * @param newRefreshToken 新刷新令牌明文（仅用于写入 Cookie，不得进入日志或响应体）
 */
public record RotateResult(SysUser user, String newRefreshToken) {
}

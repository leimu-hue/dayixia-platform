package com.dayixia.user.api.model;

import com.dayixia.user.api.enums.Role;

/**
 * 当前登录用户的只读快照。
 *
 * <p>不含任何凭证类字段（密码、令牌），可安全进入缓存与日志上下文。
 */
public record UserPrincipal(Long id, String username, Role role) {
}

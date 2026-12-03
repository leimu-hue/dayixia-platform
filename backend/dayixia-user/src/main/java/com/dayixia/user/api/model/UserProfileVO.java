package com.dayixia.user.api.model;

/**
 * 当前用户资料对象。
 *
 * <p>不承载密码字段，可安全缓存与返回前端。
 */
public record UserProfileVO(Long id, String username, String email, String nickname, String avatar, String role) {
}

package com.dayixia.user.api.model;

/**
 * 管理端用户概要对象。
 *
 * <p>不承载密码字段；时间格式 yyyy-MM-dd HH:mm:ss。
 */
public record AdminUserVO(
        Long id,
        String username,
        String email,
        String nickname,
        String avatar,
        String role,
        Integer status,
        String rejectReason,
        String lastLoginTime,
        String createTime) {
}

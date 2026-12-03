package com.dayixia.user.api.model;

/**
 * 管理端用户列表查询条件。
 *
 * <p>分页参数越界不在本对象内纠正，由 UserAdminService 统一归一化。
 */
public record UserPageQuery(Integer page, Integer size, String keyword, Integer status) {
}

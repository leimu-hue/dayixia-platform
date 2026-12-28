package com.dayixia.user.api.model;

/**
 * 管理端用户列表查询条件。
 *
 * <p>分页参数越界不在本对象内纠正，由 UserAdminService 统一归一化；
 * status 支持禁用、正常、待审核、已驳回四态，id 为可选的用户 ID 精确筛选。
 */
public record UserPageQuery(Integer page, Integer size, String keyword, Integer status, Long id) {
}

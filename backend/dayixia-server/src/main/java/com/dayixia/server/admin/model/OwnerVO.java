package com.dayixia.server.admin.model;

/**
 * 管理端项目属主出参。
 *
 * @param userId   属主用户 ID
 * @param username 属主用户名
 */
public record OwnerVO(Long userId, String username) {
}
